import { NgTemplateOutlet } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { FontAwesomeModule } from '@fortawesome/angular-fontawesome';
import { NgbModal } from '@ng-bootstrap/ng-bootstrap/modal';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { finalize, forkJoin } from 'rxjs';

import { translationNotFoundMessage } from 'app/config';
import { AccountService } from 'app/core/auth';
import { AlertService, escapeHtmlParams } from 'app/core/util';
import { Alert } from 'app/shared/alert';
import { TranslateDirective } from 'app/shared/language';
import { confirmRoleChange } from '../confirm/role-confirm-dialog';
import { RoleNamePipe } from '../role-name.pipe';
import { RoleProblem, toRoleProblem } from '../role-problem';
import { buildRoleTree } from '../role-tree';
import { IPermission, IRole, MANAGE_USERS_PERMISSION, REGISTERED_USER_ROLE } from '../role.model';
import { RoleService } from '../role.service';

/** Pagina *Ruoli* (B9b): l'albero, quanti utenti ha ogni ruolo e le azioni. */
@Component({
  selector: 'jhi-roles',
  templateUrl: './roles.html',
  styleUrl: './roles.scss',
  imports: [NgTemplateOutlet, RouterLink, FontAwesomeModule, Alert, TranslateDirective, TranslatePipe, RoleNamePipe],
})
export default class Roles {
  readonly roles = signal<IRole[]>([]);
  readonly permissions = signal<IPermission[]>([]);
  /** L'app non dichiara permessi suoi: il catalogo ha solo quello della base. */
  readonly hasOnlyBasePermissions = computed(() => this.permissions().every(({ code }) => code === MANAGE_USERS_PERMISSION));
  readonly isLoading = signal(false);
  readonly isLoaded = signal(false);
  readonly problem = signal<RoleProblem | null>(null);
  readonly tree = computed(() => buildRoleTree(this.roles()));
  /** `ROLE_USER`, che sta fuori dall'albero. */
  readonly registeredUser = computed(() => this.roles().find(role => role.code === REGISTERED_USER_ROLE));

  private readonly roleService = inject(RoleService);
  private readonly accountService = inject(AccountService);
  private readonly alertService = inject(AlertService);
  private readonly translateService = inject(TranslateService);
  private readonly modalService = inject(NgbModal);

  constructor() {
    this.load();
  }

  /** Rilegge i ruoli. Un errore già mostrato resta: lo toglie solo chi ricomincia da capo. */
  load(): void {
    this.isLoading.set(true);
    forkJoin([this.roleService.query(), this.roleService.permissions()])
      .pipe(finalize(() => this.isLoading.set(false)))
      .subscribe({
        next: ([roles, permissions]) => {
          this.roles.set(roles);
          this.permissions.set(permissions);
          this.isLoaded.set(true);
        },
        error: (error: HttpErrorResponse) => this.problem.set(toRoleProblem(error)),
      });
  }

  refresh(): void {
    this.problem.set(null);
    this.load();
  }

  /** Il nome di un permesso, o il codice se l'app non ha il testo. */
  permissionLabel(code: string): string {
    const key = this.permissions().find(permission => permission.code === code)?.labelKey;
    const label: string = key ? this.translateService.instant(key) : code;
    return label.startsWith(translationNotFoundMessage) ? code : label;
  }

  delete(role: IRole): void {
    this.problem.set(null);
    const children = this.roles().filter(({ parentCode }) => parentCode === role.code);
    if (children.length > 0) {
      this.explainChildren(
        role,
        children.map(({ name }) => name),
      );
    } else {
      this.confirmDelete(role, role.userCount);
    }
  }

  private confirmDelete(role: IRole, users: number): void {
    confirmRoleChange(this.modalService, { kind: 'delete', name: role.name, users }).subscribe(() =>
      this.roleService.delete(role.code, users > 0).subscribe({
        next: () => {
          this.alertService.addAlert({
            type: 'success',
            translationKey: 'roles.deleted',
            translationParams: escapeHtmlParams({ name: role.name }),
          });
          this.accountService.refreshAccess();
          this.load();
        },
        error: (error: HttpErrorResponse) => this.onDeleteError(role, toRoleProblem(error)),
      }),
    );
  }

  /** L'elenco può essere vecchio: se nel frattempo il ruolo è stato assegnato, si chiede di nuovo con il numero giusto. */
  private onDeleteError(role: IRole, problem: RoleProblem): void {
    if (problem.key === 'error.roleAssigned') {
      this.confirmDelete(role, Number(problem.params.count));
    } else if (problem.key === 'error.roleHasChildren') {
      this.explainChildren(role, problem.params.roles as string[]);
    } else {
      this.problem.set(problem);
    }
    this.load();
  }

  private explainChildren(role: IRole, roles: string[]): void {
    confirmRoleChange(this.modalService, { kind: 'hasChildren', name: role.name, roles });
  }
}
