import { AbstractControl, ValidationErrors } from '@angular/forms';

export const PASSWORD_MIN_LENGTH = 10;

/** Password: at least 10 characters, one letter and one digit. */
export function passwordStrengthValidator(control: AbstractControl): ValidationErrors | null {
  const value = String(control.value ?? '');
  if (!value) {
    return null;
  }
  return value.length >= PASSWORD_MIN_LENGTH && /\p{L}/u.test(value) && /\d/.test(value)
    ? null
    : { passwordStrength: true };
}

export const PASSWORD_MAX_BYTES = 72;

/** Password must fit in 72 UTF-8 bytes (bcrypt limit). */
export function maxBytesValidator(maxBytes: number) {
  return (control: AbstractControl): ValidationErrors | null => {
    const bytes = new TextEncoder().encode(String(control.value ?? '')).length;
    return bytes > maxBytes ? { maxbytes: { requiredBytes: maxBytes, actualBytes: bytes } } : null;
  };
}

/** Contract limits shared by the forms. */
export const LIMITS = {
  email: 254,
  name: 80,
  displayName: 100,
  city: 100,
  bio: 2000,
  password: 72,
  cuisinesMaxItems: 10,
  cuisineMaxLength: 50,
} as const;

/** Checkbox that must be ticked. Reports `requiredTrue` (Validators.requiredTrue reports `required`). */
export function mustBeTrueValidator(control: AbstractControl): ValidationErrors | null {
  return control.value === true ? null : { requiredTrue: true };
}

/** Group validator: sets a `mismatch` error on `confirmKey` when it differs from `key`. */
export function matchValidator(key: string, confirmKey: string) {
  return (group: AbstractControl): ValidationErrors | null => {
    const a = group.get(key)?.value;
    const confirm = group.get(confirmKey);
    if (!confirm) {
      return null;
    }
    const mismatch = !!confirm.value && a !== confirm.value;
    const { mismatch: _removed, ...others } = confirm.errors ?? {};
    confirm.setErrors(mismatch ? { ...others, mismatch: true } : Object.keys(others).length ? others : null);
    return null;
  };
}

/** Returns the Italian message of the first error of a control, or null. */
export function errorMessage(control: AbstractControl | null, label: string): string | null {
  if (!control || !control.errors || !(control.touched || control.dirty)) {
    return null;
  }
  const errors = control.errors;
  if (errors['server']) {
    return String(errors['server']);
  }
  if (errors['maxbytes']) {
    return `${label}: massimo ${errors['maxbytes'].requiredBytes} byte (alcuni caratteri speciali ne occupano più di uno).`;
  }
  if (errors['required']) {
    return `${label}: campo obbligatorio.`;
  }
  if (errors['email']) {
    return 'Inserisci un indirizzo email valido.';
  }
  if (errors['passwordStrength']) {
    return `La password deve avere almeno ${PASSWORD_MIN_LENGTH} caratteri, una lettera e un numero.`;
  }
  if (errors['mismatch']) {
    return 'Le password non coincidono.';
  }
  if (errors['requiredTrue']) {
    return 'Devi accettare l\'informativa sulla privacy per continuare.';
  }
  if (errors['maxlength']) {
    return `${label}: massimo ${errors['maxlength'].requiredLength} caratteri.`;
  }
  return `${label}: valore non valido.`;
}
