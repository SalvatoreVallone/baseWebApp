import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, OnInit, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';

import { FontAwesomeModule } from '@fortawesome/angular-fontawesome';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { finalize } from 'rxjs';

import { RoleProblem } from 'app/admin/roles/role-problem';
import { LANGUAGES } from 'app/config';
import { AlertService, escapeHtmlParams } from 'app/core/util';
import { FindLanguageFromKeyPipe, TranslateDirective } from 'app/shared/language';
import { AssignableRole } from '../managed-user.model';
import { ManagedUserService, toManagedUserProblem } from '../managed-user.service';

import { ManagedUserRoleField } from './managed-user-role-field';

// Come Constants.LOGIN_REGEX.
const LOGIN_PATTERN = '^[a-zA-Z0-9!$&*+=?^_`{|}~.-]+@[a-zA-Z0-9-]+(?:\\.[a-zA-Z0-9-]+)*$|^[_.@A-Za-z0-9-]+$'; // NOSONAR

/** Creazione di un utente da parte di chi lo gestirà (B9c): la password la sceglie l'utente, dal link che riceve per email. */
@Component({
  selector: 'jhi-managed-user-create',
  templateUrl: './managed-user-create.html',
  imports: [
    ReactiveFormsModule,
    RouterLink,
    FontAwesomeModule,
    TranslateDirective,
    TranslatePipe,
    FindLanguageFromKeyPipe,
    ManagedUserRoleField,
  ],
})
export default class ManagedUserCreate implements OnInit {
  readonly languages = LANGUAGES;

  /** I ruoli che si possono assegnare, `null` finché non si sa: senza ruoli non si può creare nessuno. */
  readonly roles = signal<AssignableRole[] | null>(null);
  readonly selected = signal<string[]>([]);
  readonly isSubmitted = signal(false);
  readonly isSaving = signal(false);
  readonly problem = signal<RoleProblem | null>(null);

  readonly editForm = new FormGroup({
    login: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.maxLength(50), Validators.pattern(LOGIN_PATTERN)],
    }),
    email: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.email, Validators.minLength(5), Validators.maxLength(254)],
    }),
    firstName: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(50)] }),
    lastName: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(50)] }),
    langKey: new FormControl(inject(TranslateService).getCurrentLang() ?? LANGUAGES[0], { nonNullable: true }),
  });

  private readonly managedUserService = inject(ManagedUserService);
  private readonly alertService = inject(AlertService);
  private readonly router = inject(Router);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  ngOnInit(): void {
    this.managedUserService.assignableRoles().subscribe({
      next: roles => this.roles.set(roles),
      error: (error: HttpErrorResponse) => this.problem.set(toManagedUserProblem(error)),
    });
  }

  save(): void {
    // Il pulsante non è `disabled` durante il salvataggio, per non perdere il focus: il secondo clic si ferma qui.
    if (this.isSaving()) {
      return;
    }
    this.problem.set(null);
    this.isSubmitted.set(true);
    if (this.editForm.invalid || this.selected().length === 0) {
      this.editForm.markAllAsTouched();
      this.focusFirstError();
      return;
    }
    const { login, firstName, lastName, email, langKey } = this.editForm.getRawValue();
    this.isSaving.set(true);
    this.managedUserService
      .create({ login, firstName: firstName.trim() || null, lastName: lastName.trim() || null, email, langKey, roles: this.selected() })
      .pipe(finalize(() => this.isSaving.set(false)))
      .subscribe({
        next: created => {
          this.alertService.addAlert({
            type: 'success',
            translationKey: 'managedUsers.created',
            translationParams: escapeHtmlParams({ login: created.login, email: created.email }),
          });
          this.router.navigate(['/managed-users']);
        },
        error: (error: HttpErrorResponse) => this.problem.set(toManagedUserProblem(error)),
      });
  }

  /** Il pulsante è in fondo: senza spostarsi, l'errore potrebbe restare fuori dallo schermo. */
  private focusFirstError(): void {
    const field = Object.entries(this.editForm.controls).find(([, control]) => control.invalid)?.[0];
    this.host.nativeElement.querySelector<HTMLElement>(field ? `#field_${field}` : '[data-cy="userRole"]')?.focus();
  }
}
