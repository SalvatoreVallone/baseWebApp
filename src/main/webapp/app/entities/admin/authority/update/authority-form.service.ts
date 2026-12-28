import { Service } from '@angular/core';
import { FormControl, FormGroup, Validators } from '@angular/forms';

import { IAuthority, NewAuthority } from '../authority.model';

/**
 * A partial Type with required key is used as form input.
 */
type PartialWithRequiredKeyOf<T extends { name: unknown }> = Partial<Omit<T, 'name'>> & { name: T['name'] };

/**
 * Type for createFormGroup and resetForm argument.
 * It accepts IAuthority for edit and NewAuthorityFormGroupInput for create.
 */
type AuthorityFormGroupInput = IAuthority | PartialWithRequiredKeyOf<NewAuthority>;

type AuthorityFormDefaults = Pick<NewAuthority, 'name'>;

type AuthorityFormGroupContent = {
  name: FormControl<IAuthority['name'] | NewAuthority['name']>;
};

export type AuthorityFormGroup = FormGroup<AuthorityFormGroupContent>;

@Service()
export class AuthorityFormService {
  createAuthorityFormGroup(authority?: AuthorityFormGroupInput): AuthorityFormGroup {
    const authorityRawValue = {
      ...this.getFormDefaults(),
      ...(authority ?? { name: null }),
    };

    return new FormGroup<AuthorityFormGroupContent>({
      name: new FormControl(authorityRawValue.name, {
        nonNullable: true,
        // B11: la stessa regola del backend: spazi, barre o soli punti rendono il ruolo impossibile da aprire o cancellare.
        validators: [Validators.required, Validators.maxLength(50), Validators.pattern('^[_.-]*[A-Za-z0-9][A-Za-z0-9_.-]*$')],
      }),
    });
  }

  getAuthority(form: AuthorityFormGroup): NewAuthority {
    return form.getRawValue() as NewAuthority;
  }

  resetForm(form: AuthorityFormGroup, authority: AuthorityFormGroupInput): void {
    const authorityRawValue = { ...this.getFormDefaults(), ...authority };
    form.reset({
      ...authorityRawValue,
      name: { value: authorityRawValue.name, disabled: authorityRawValue.name !== null },
    });
  }

  private getFormDefaults(): AuthorityFormDefaults {
    return {
      name: null,
    };
  }
}
