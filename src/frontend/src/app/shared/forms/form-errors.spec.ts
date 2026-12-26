import { FormControl, FormGroup } from '@angular/forms';
import { errorMessage, matchValidator, notBlankValidator, passwordStrengthValidator } from './form-errors';

describe('passwordStrengthValidator', () => {
  const check = (v: string | null) => passwordStrengthValidator(new FormControl(v));

  it('accepts empty value (required handles it)', () => {
    expect(check('')).toBeNull();
    expect(check(null)).toBeNull();
  });
  it('accepts 10+ chars with a letter and a digit', () => {
    expect(check('abcdefghi1')).toBeNull();
  });
  it('accepts non-ASCII letters (\\p{L})', () => {
    expect(check('èèèèèèèèè1')).toBeNull();
  });
  it('rejects shorter than 10', () => {
    expect(check('abcdefg12')).toEqual({ passwordStrength: true });
  });
  it('rejects without digit', () => {
    expect(check('abcdefghijk')).toEqual({ passwordStrength: true });
  });
  it('rejects without letter', () => {
    expect(check('1234567890')).toEqual({ passwordStrength: true });
  });
});

describe('notBlankValidator', () => {
  const check = (v: unknown) => notBlankValidator(new FormControl(v));

  it('rejects whitespace-only strings', () => {
    expect(check('   ')).toEqual({ notBlank: true });
    expect(check('\t\n')).toEqual({ notBlank: true });
  });
  it('accepts empty (required handles it), text and arrays', () => {
    expect(check('')).toBeNull();
    expect(check(null)).toBeNull();
    expect(check(' a ')).toBeNull();
    expect(check([])).toBeNull();
  });
  it('has an Italian message', () => {
    const c = new FormControl('  ');
    c.markAsTouched();
    c.setErrors({ notBlank: true });
    expect(errorMessage(c, 'Nome')).toBe('Nome: non può contenere solo spazi.');
  });
  it('maxlength message on arrays does not say characters', () => {
    const c = new FormControl(['a', 'b']);
    c.markAsTouched();
    c.setErrors({ maxlength: { requiredLength: 1, actualLength: 2 } });
    expect(errorMessage(c, 'Cucine')).toBe('Cucine: massimo 1 elementi.');
  });
});

describe('matchValidator', () => {
  function group(a: string, b: string) {
    return new FormGroup(
      { password: new FormControl(a), confirm: new FormControl(b) },
      { validators: matchValidator('password', 'confirm') },
    );
  }

  it('sets mismatch on the confirm control when different', () => {
    const g = group('abcdefghi1', 'other');
    expect(g.controls.confirm.errors).toEqual({ mismatch: true });
  });
  it('clears mismatch when equal', () => {
    const g = group('abcdefghi1', 'abcdefghi1');
    expect(g.controls.confirm.errors).toBeNull();
  });
  it('does not flag an empty confirm', () => {
    expect(group('abcdefghi1', '').controls.confirm.errors).toBeNull();
  });
  it('recomputes when the password changes', () => {
    const g = group('abcdefghi1', 'abcdefghi1');
    g.controls.password.setValue('changedpass1');
    expect(g.controls.confirm.errors).toEqual({ mismatch: true });
    g.controls.password.setValue('abcdefghi1');
    expect(g.controls.confirm.errors).toBeNull();
  });
});

describe('errorMessage', () => {
  it('returns null for untouched pristine control', () => {
    const c = new FormControl('');
    c.setErrors({ required: true });
    expect(errorMessage(c, 'Nome')).toBeNull();
  });
  it('returns messages once touched', () => {
    const c = new FormControl('');
    c.markAsTouched();
    c.setErrors({ required: true });
    expect(errorMessage(c, 'Nome')).toBe('Nome: campo obbligatorio.');
    c.setErrors({ email: true });
    expect(errorMessage(c, 'Email')).toBe('Inserisci un indirizzo email valido.');
    c.setErrors({ mismatch: true });
    expect(errorMessage(c, 'x')).toBe('Le password non coincidono.');
    c.setErrors({ requiredTrue: true });
    expect(errorMessage(c, 'x')).toContain('privacy');
    c.setErrors({ passwordStrength: true });
    expect(errorMessage(c, 'x')).toContain('almeno 10 caratteri');
  });
  it('server error takes precedence', () => {
    const c = new FormControl('');
    c.markAsTouched();
    c.setErrors({ required: true, server: 'Errore server' });
    expect(errorMessage(c, 'x')).toBe('Errore server');
  });
  it('returns null for null control', () => {
    expect(errorMessage(null, 'x')).toBeNull();
  });
});
