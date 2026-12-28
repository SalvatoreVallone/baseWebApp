import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, inject, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, ParamMap, Router, RouterLink } from '@angular/router';

import { FontAwesomeModule } from '@fortawesome/angular-fontawesome';
import { NgbModal } from '@ng-bootstrap/ng-bootstrap/modal';
import { NgbPagination } from '@ng-bootstrap/ng-bootstrap/pagination';
import { TranslatePipe } from '@ngx-translate/core';
import { EMPTY, Subject, catchError, combineLatest, finalize, startWith, switchMap, take } from 'rxjs';

import { RoleBadges } from 'app/admin/roles/role-badges';
import { RoleProblem } from 'app/admin/roles/role-problem';
import { ITEMS_PER_PAGE, PAGE_HEADER, SORT, TOTAL_COUNT_RESPONSE_HEADER } from 'app/config';
import { AlertService, escapeHtmlParams } from 'app/core/util';
import { Alert } from 'app/shared/alert';
import { FormatMediumDatePipe } from 'app/shared/date';
import { TranslateDirective } from 'app/shared/language';
import { ItemCount } from 'app/shared/pagination';
import { SortByDirective, SortDirective, SortService, type SortState, sortStateSignal } from 'app/shared/sort';
import { ManagedUserDeactivateDialog } from '../deactivate/managed-user-deactivate-dialog';
import { AssignableRole, IManagedUser } from '../managed-user.model';
import { ManagedUserService, toManagedUserProblem } from '../managed-user.service';

const DEFAULT_SORT = 'login,asc';

/** Gli utenti che stanno sotto chi usa la pagina (B9c). */
@Component({
  selector: 'jhi-managed-users',
  templateUrl: './managed-users.html',
  imports: [
    RouterLink,
    FontAwesomeModule,
    Alert,
    SortDirective,
    SortByDirective,
    TranslateDirective,
    TranslatePipe,
    FormatMediumDatePipe,
    NgbPagination,
    ItemCount,
    RoleBadges,
  ],
})
export default class ManagedUsers {
  readonly itemsPerPage = ITEMS_PER_PAGE;
  readonly users = signal<IManagedUser[]>([]);
  readonly totalItems = signal(0);
  readonly page = signal(1);
  readonly isLoading = signal(false);
  readonly isLoaded = signal(false);
  readonly problem = signal<RoleProblem | null>(null);
  /** I ruoli che si possono assegnare, `null` finché non si sa: servono per i nomi e per sapere se si può creare. */
  readonly roles = signal<AssignableRole[] | null>(null);

  sortState = sortStateSignal({});

  private readonly refresh = new Subject<void>();
  private readonly heading = viewChild.required<ElementRef<HTMLElement>>('heading');

  private readonly managedUserService = inject(ManagedUserService);
  private readonly alertService = inject(AlertService);
  private readonly sortService = inject(SortService);
  private readonly modalService = inject(NgbModal);
  private readonly activatedRoute = inject(ActivatedRoute);
  private readonly router = inject(Router);

  constructor() {
    combineLatest([this.activatedRoute.queryParamMap, this.refresh.pipe(startWith(undefined))])
      .pipe(
        // Una richiesta nuova annulla quella in corso: una risposta in ritardo non sostituisce la pagina giusta.
        switchMap(([params]) => this.query(params)),
        takeUntilDestroyed(),
      )
      .subscribe(({ body, headers }) => {
        this.users.set(body ?? []);
        this.totalItems.set(Number(headers.get(TOTAL_COUNT_RESPONSE_HEADER)));
        this.isLoaded.set(true);
      });
    this.loadRoles();
  }

  load(): void {
    this.problem.set(null);
    this.refresh.next();
    this.loadRoles();
  }

  fullName({ firstName, lastName }: IManagedUser): string {
    return [firstName, lastName].filter(Boolean).join(' ');
  }

  deactivate({ login }: IManagedUser): void {
    const modalRef = this.modalService.open(ManagedUserDeactivateDialog, { backdrop: 'static', ariaLabelledBy: 'deactivate-heading' });
    modalRef.componentInstance.login = login;
    modalRef.closed
      .pipe(
        // Una volta sola, anche con un doppio clic durante la chiusura.
        take(1),
        switchMap(() => this.managedUserService.deactivate(login)),
      )
      .subscribe({
        next: () => {
          this.alertService.addAlert({
            type: 'success',
            translationKey: 'managedUsers.deactivated',
            translationParams: escapeHtmlParams({ login }),
          });
          // Il pulsante usato sparisce: il focus passa al titolo, che resta.
          this.heading().nativeElement.focus();
          this.load();
        },
        error: (error: HttpErrorResponse) => {
          // Prima l'elenco aggiornato, che toglie il messaggio di prima, poi il motivo.
          this.load();
          this.problem.set(toManagedUserProblem(error));
        },
      });
  }

  navigate(page: number, sortState: SortState): void {
    this.router.navigate(['./'], {
      relativeTo: this.activatedRoute,
      queryParams: { page, sort: this.sortService.buildSortParam(sortState) },
    });
  }

  private query(params: ParamMap): ReturnType<ManagedUserService['query']> {
    const page = Math.max(1, Math.trunc(Number(params.get(PAGE_HEADER))) || 1);
    this.page.set(page);
    this.sortState.set(this.sortService.parseSortParam(params.get(SORT) ?? DEFAULT_SORT));
    this.isLoading.set(true);
    const sort = this.sortService.buildSortParam(this.sortState());
    return this.managedUserService.query({ page: page - 1, size: ITEMS_PER_PAGE, sort }).pipe(
      catchError((error: HttpErrorResponse) => {
        this.problem.set(toManagedUserProblem(error));
        if (error.status === 403) {
          // Il permesso è stato tolto con la pagina aperta: niente più elenco né pulsanti.
          this.users.set([]);
          this.totalItems.set(0);
          this.isLoaded.set(false);
        }
        return EMPTY;
      }),
      finalize(() => this.isLoading.set(false)),
    );
  }

  private loadRoles(): void {
    this.managedUserService.assignableRoles().subscribe({
      next: roles => this.roles.set(roles),
      // Restano i codici al posto dei nomi; se il problema è più grande, lo mostra l'elenco.
      error: () => this.roles.set(null),
    });
  }
}
