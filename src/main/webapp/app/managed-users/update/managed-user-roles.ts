import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, OnInit, inject, input, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';

import { FontAwesomeModule } from '@fortawesome/angular-fontawesome';
import { TranslatePipe } from '@ngx-translate/core';
import { finalize, forkJoin } from 'rxjs';

import { RoleProblem } from 'app/admin/roles/role-problem';
import { AlertService, escapeHtmlParams } from 'app/core/util';
import { TranslateDirective } from 'app/shared/language';
import { AssignableRole, IManagedUser } from '../managed-user.model';
import { ManagedUserService, toManagedUserProblem } from '../managed-user.service';

import { ManagedUserRoleField } from './managed-user-role-field';

/** I ruoli di un utente gestito (B9c). Gli altri dati si vedono soltanto: li cambia un amministratore o l'utente stesso. */
@Component({
  selector: 'jhi-managed-user-roles',
  templateUrl: './managed-user-roles.html',
  imports: [RouterLink, FontAwesomeModule, TranslateDirective, TranslatePipe, ManagedUserRoleField],
})
export default class ManagedUserRoles implements OnInit {
  /** Dalla query. */
  readonly login = input<string>();

  readonly user = signal<IManagedUser | null>(null);
  readonly roles = signal<AssignableRole[]>([]);
  readonly selected = signal<string[]>([]);
  readonly isSubmitted = signal(false);
  readonly isSaving = signal(false);
  readonly problem = signal<RoleProblem | null>(null);

  private readonly managedUserService = inject(ManagedUserService);
  private readonly alertService = inject(AlertService);
  private readonly router = inject(Router);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  ngOnInit(): void {
    const login = this.login();
    if (!login) {
      this.problem.set({ key: 'managedUsers.notFound', params: {} });
      return;
    }
    forkJoin([this.managedUserService.find(login), this.managedUserService.assignableRoles()]).subscribe({
      next: ([user, roles]) => {
        this.roles.set(roles);
        this.selected.set(user.roles);
        this.user.set(user);
      },
      error: (error: HttpErrorResponse) => this.problem.set(toManagedUserProblem(error)),
    });
  }

  save(): void {
    // Il pulsante non è `disabled` durante il salvataggio, per non perdere il focus: il secondo clic si ferma qui.
    if (this.isSaving()) {
      return;
    }
    const user = this.user();
    this.problem.set(null);
    this.isSubmitted.set(true);
    if (!user || this.selected().length === 0) {
      this.host.nativeElement.querySelector<HTMLElement>('[data-cy="userRole"]')?.focus();
      return;
    }
    this.isSaving.set(true);
    this.managedUserService
      .replaceRoles(user.login, this.selected())
      .pipe(finalize(() => this.isSaving.set(false)))
      .subscribe({
        next: ({ login }) => {
          this.alertService.addAlert({
            type: 'success',
            translationKey: 'managedUsers.rolesSaved',
            translationParams: escapeHtmlParams({ login }),
          });
          this.router.navigate(['/managed-users']);
        },
        error: (error: HttpErrorResponse) => this.problem.set(toManagedUserProblem(error)),
      });
  }
}
