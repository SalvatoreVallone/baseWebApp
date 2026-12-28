import { AbstractControl, ValidationErrors } from '@angular/forms';

/** B11: BCrypt accetta 72 byte, non caratteri: in UTF-8 una lettera accentata ne occupa 2, un simbolo fino a 4. */
const MAX_BYTES = 72;

/** Stesso limite del backend per una password nuova. L'errore è `maxlength`, che i form mostrano già. */
export const passwordMaxBytes = (control: AbstractControl<string>): ValidationErrors | null => {
  const actualLength = new TextEncoder().encode(control.value).length;
  return actualLength > MAX_BYTES ? { maxlength: { requiredLength: MAX_BYTES, actualLength } } : null;
};
