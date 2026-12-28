import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';

import { FontAwesomeModule } from '@fortawesome/angular-fontawesome';
import { Observable, finalize, forkJoin } from 'rxjs';

import { RoleNamePipe } from 'app/admin/roles/role-name.pipe';
import { buildRoleTree, flattenRoleTree } from 'app/admin/roles/role-tree';
import { IRole, REGISTERED_USER_ROLE } from 'app/admin/roles/role.model';
import { RoleService } from 'app/admin/roles/role.service';
import { LANGUAGES } from 'app/config';
import { AlertError } from 'app/shared/alert';
import { FindLanguageFromKeyPipe, TranslateDirective } from 'app/shared/language';
import { UserManagementService } from '../service/user-management.service';
import { IUserManagement, NewUserManagement } from '../user-management.model';

import { UserManagementFormGroup, UserManagementFormService } from './user-management-form.service';

/** B9b: un ruolo da assegnare; senza `role` è un'authority creata a mano prima di B9b, che ha solo il codice. */
interface RoleChoice {
  code: string;
  role?: IRole;
  depth: number;
}

@Component({
  selector: 'jhi-user-management-update',
  templateUrl: './user-management-update.html',
  imports: [TranslateDirective, FindLanguageFromKeyPipe, FontAwesomeModule, AlertError, ReactiveFormsModule, RoleNamePipe],
})
export class UserManagementUpdate implements OnInit {
  readonly isSaving = signal(false);
  userManagement: IUserManagement | null = null;
  langKeyValues = LANGUAGES;

  readonly roles = signal<IRole[]>([]);
  readonly rolesUnavailable = signal(false);
  /** Il ruolo base, l'albero, poi le authority che non sono ruoli: restano assegnabili e non si perdono salvando. */
  readonly roleChoices = computed<RoleChoice[]>(() => {
    const roles = this.roles();
    const base = roles.filter(role => role.code === REGISTERED_USER_ROLE).map(role => ({ role, depth: 0 }));
    const known = [...base, ...flattenRoleTree(buildRoleTree(roles))].map(({ role, depth }) => ({ code: role.code, role, depth }));
    const others = [...this.assignableCodes(), ...this.assignedCodes()].filter(code => !known.some(choice => choice.code === code));
    return [...known, ...[...new Set(others)].map(code => ({ code, depth: 0 }))];
  });

  protected userManagementService = inject(UserManagementService);
  protected userManagementFormService = inject(UserManagementFormService);
  protected activatedRoute = inject(ActivatedRoute);
  protected readonly roleService = inject(RoleService);

  // eslint-disable-next-line @typescript-eslint/member-ordering
  editForm: UserManagementFormGroup = this.userManagementFormService.createUserManagementFormGroup();

  private readonly assignableCodes = signal<string[]>([]);
  private readonly assignedCodes = signal<string[]>([]);

  ngOnInit(): void {
    this.loadRoles();
    this.activatedRoute.data.subscribe(({ userManagement }) => {
      this.userManagement = userManagement;
      if (userManagement) {
        this.updateForm(userManagement);
      }
    });
  }

  previousState(): void {
    globalThis.history.back();
  }

  /** B9b: cambia solo il ruolo indicato, gli altri restano com'erano anche se non sono nell'elenco. */
  toggleRole(code: string, isAssigned: boolean): void {
    const control = this.editForm.controls.authorities;
    const others = (control.value ?? []).filter(assigned => assigned !== code);
    control.setValue(isAssigned ? [...others, code] : others);
  }

  save(): void {
    this.isSaving.set(true);
    const userManagement = this.userManagementFormService.getUserManagement(this.editForm);
    if (userManagement.id === null) {
      this.subscribeToSaveResponse(this.userManagementService.create(userManagement as NewUserManagement));
    } else {
      this.subscribeToSaveResponse(this.userManagementService.update(userManagement as IUserManagement));
    }
  }

  protected loadRoles(): void {
    forkJoin([this.roleService.query(), this.roleService.assignableCodes()]).subscribe({
      next: ([roles, codes]) => {
        this.roles.set(roles);
        this.assignableCodes.set(codes);
      },
      error: () => this.rolesUnavailable.set(true),
    });
  }

  protected subscribeToSaveResponse(result: Observable<IUserManagement | null>): void {
    result.pipe(finalize(() => this.onSaveFinalize())).subscribe({
      next: () => this.onSaveSuccess(),
      error: () => this.onSaveError(),
    });
  }

  protected onSaveSuccess(): void {
    this.previousState();
  }

  protected onSaveError(): void {
    // Api for inheritance.
  }

  protected onSaveFinalize(): void {
    this.isSaving.set(false);
  }

  protected updateForm(userManagement: IUserManagement): void {
    this.userManagement = userManagement;
    this.assignedCodes.set(userManagement.authorities ?? []);
    this.userManagementFormService.resetForm(this.editForm, userManagement);
  }
}
