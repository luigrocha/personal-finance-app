import { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';

/** Fails with `{ regex: message }` when the value is not a valid JavaScript/Java-compatible regex. */
export const regexValidator: ValidatorFn = (control: AbstractControl<string | null>): ValidationErrors | null => {
  const value = control.value;
  if (!value) return null;
  try {
    new RegExp(value);
    return null;
  } catch (e) {
    return { regex: (e as Error).message };
  }
};
