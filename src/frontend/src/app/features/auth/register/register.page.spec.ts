import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { errorMessage } from '../../../shared/forms/form-errors';
import { RegisterPage, createRegisterForm, findControl } from './register.page';

describe('createRegisterForm', () => {
  const valid = {
    firstName: 'A', lastName: 'B', email: 'a@b.it',
    password: 'abcdefghi1', confirmPassword: 'abcdefghi1', privacyAccepted: true,
  };

  it('starts as CLIENTE with chefProfile disabled', () => {
    const f = createRegisterForm();
    expect(f.controls.role.value).toBe('CLIENTE');
    expect(f.controls.chefProfile.disabled).toBe(true);
  });

  it('disabled chefProfile does not block validity', () => {
    const f = createRegisterForm();
    f.patchValue(valid);
    expect(f.valid).toBe(true);
  });

  it('enabled chefProfile requires its fields', () => {
    const f = createRegisterForm();
    f.patchValue(valid);
    f.controls.chefProfile.enable();
    expect(f.valid).toBe(false);
    f.controls.chefProfile.setValue({ displayName: 'Chef', city: 'Roma', bio: 'bio', cuisines: ['it'] });
    expect(f.valid).toBe(true);
  });

  it('empty cuisines list is invalid for chef', () => {
    const f = createRegisterForm();
    f.controls.chefProfile.enable();
    expect(f.controls.chefProfile.controls.cuisines.hasError('required')).toBe(true);
  });

  it('rejects weak password, mismatch, and unaccepted privacy', () => {
    const f = createRegisterForm();
    f.patchValue({ password: 'short1', confirmPassword: 'different' });
    expect(f.controls.password.hasError('passwordStrength')).toBe(true);
    expect(f.controls.confirmPassword.hasError('mismatch')).toBe(true);
    expect(f.controls.privacyAccepted.invalid).toBe(true);
  });

  it('shows the privacy-specific message when privacy is not accepted', () => {
    const f = createRegisterForm();
    f.controls.privacyAccepted.markAsTouched();
    expect(errorMessage(f.controls.privacyAccepted, 'Privacy')).toContain('informativa sulla privacy');
  });

  it('enforces contract length limits', () => {
    const f = createRegisterForm();
    f.controls.chefProfile.enable();
    const c = f.controls;
    c.email.setValue('a'.repeat(250) + '@b.it');
    c.firstName.setValue('a'.repeat(81));
    c.lastName.setValue('a'.repeat(81));
    c.chefProfile.controls.displayName.setValue('a'.repeat(101));
    c.chefProfile.controls.city.setValue('a'.repeat(101));
    c.chefProfile.controls.bio.setValue('a'.repeat(2001));
    c.chefProfile.controls.cuisines.setValue(Array.from({ length: 11 }, (_, i) => `c${i}`));
    for (const ctrl of [c.email, c.firstName, c.lastName, c.chefProfile.controls.displayName,
      c.chefProfile.controls.city, c.chefProfile.controls.bio, c.chefProfile.controls.cuisines]) {
      expect(ctrl.hasError('maxlength')).toBe(true);
    }
    c.firstName.setValue('a'.repeat(80));
    expect(c.firstName.hasError('maxlength')).toBe(false);
  });

  it('password: max 72 characters and max 72 UTF-8 bytes', () => {
    const f = createRegisterForm();
    f.controls.password.setValue('a1'.repeat(36));
    expect(f.controls.password.errors).toBeNull();
    f.controls.password.setValue('a1'.repeat(36) + 'a');
    expect(f.controls.password.hasError('maxlength')).toBe(true);
    // 40 chars but 80 bytes
    f.controls.password.setValue('è'.repeat(39) + '1');
    expect(f.controls.password.hasError('maxlength')).toBe(false);
    expect(f.controls.password.hasError('maxbytes')).toBe(true);
  });

  it('accepts non-ASCII letters in the password', () => {
    const f = createRegisterForm();
    f.controls.password.setValue('èèèèèèèèè1');
    expect(f.controls.password.hasError('passwordStrength')).toBe(false);
  });

  it('findControl resolves nested paths', () => {
    const f = createRegisterForm();
    expect(findControl(f, 'chefProfile.city')).toBe(f.controls.chefProfile.controls.city);
    expect(findControl(f, 'email')).toBe(f.controls.email);
    expect(findControl(f, 'unknown.field')).toBeNull();
  });
});

describe('RegisterPage', () => {
  let http: HttpTestingController;
  let router: Router;

  function setup() {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    const fixture = TestBed.createComponent(RegisterPage);
    fixture.detectChanges();
    return fixture;
  }
  type Fixture = ReturnType<typeof setup>;

  const setVal = (f: Fixture, id: string, v: string) => {
    const i = f.nativeElement.querySelector(`#${id}`) as HTMLInputElement;
    i.value = v;
    i.dispatchEvent(new Event('input'));
  };
  function fillClient(f: Fixture) {
    setVal(f, 'firstName', ' Mario ');
    setVal(f, 'lastName', 'Rossi');
    setVal(f, 'email', 'mario@example.com');
    setVal(f, 'password', 'abcdefghi1');
    setVal(f, 'confirmPassword', 'abcdefghi1');
    (f.nativeElement.querySelector('#privacyAccepted') as HTMLInputElement).click();
    f.detectChanges();
  }
  const submit = (f: Fixture) => {
    f.nativeElement.querySelector('form').dispatchEvent(new Event('submit'));
    f.detectChanges();
  };

  it('submits a client without chefProfile and goes to /login?registered=1', () => {
    const f = setup();
    const nav = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    fillClient(f);
    submit(f);
    const req = http.expectOne('/api/auth/register');
    expect(req.request.body).toEqual({
      email: 'mario@example.com', password: 'abcdefghi1', firstName: 'Mario',
      lastName: 'Rossi', role: 'CLIENTE', privacyAccepted: true,
    });
    req.flush({});
    expect(nav).toHaveBeenCalledWith(['/login'], { queryParams: { registered: '1' } });
  });

  it('does not submit when invalid', () => {
    const f = setup();
    submit(f);
    http.expectNone('/api/auth/register');
  });

  it('chef toggle shows extra fields and includes chefProfile in the request', () => {
    const f = setup();
    expect(f.nativeElement.querySelector('#displayName')).toBeNull();
    (f.nativeElement.querySelector('input[value=CHEF]') as HTMLInputElement).click();
    f.detectChanges();
    expect(f.nativeElement.querySelector('#displayName')).not.toBeNull();
    fillClient(f);
    setVal(f, 'displayName', 'Chef Mario');
    setVal(f, 'city', 'Roma');
    setVal(f, 'bio', 'Cucino bene');
    const chip = f.nativeElement.querySelector('#cuisines') as HTMLInputElement;
    chip.value = 'italiana';
    chip.dispatchEvent(new Event('input'));
    chip.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', cancelable: true }));
    f.detectChanges();
    vi.spyOn(router, 'navigate').mockResolvedValue(true);
    submit(f);
    const req = http.expectOne('/api/auth/register');
    expect(req.request.body.role).toBe('CHEF');
    expect(req.request.body.chefProfile).toEqual({
      displayName: 'Chef Mario', city: 'Roma', bio: 'Cucino bene', cuisines: ['italiana'],
    });
    req.flush({});
  });

  it('switching back to client removes chefProfile from the request', () => {
    const f = setup();
    (f.nativeElement.querySelector('input[value=CHEF]') as HTMLInputElement).click();
    f.detectChanges();
    (f.nativeElement.querySelector('input[value=CLIENTE]') as HTMLInputElement).click();
    f.detectChanges();
    fillClient(f);
    submit(f);
    expect(http.expectOne('/api/auth/register').request.body.chefProfile).toBeUndefined();
  });

  it('409 shows the error on the email field', () => {
    const f = setup();
    fillClient(f);
    submit(f);
    http.expectOne('/api/auth/register').flush({ status: 409 }, { status: 409, statusText: 'C' });
    f.detectChanges();
    expect(f.nativeElement.querySelector('#email-error').textContent).toContain(
      'Esiste già un account con questa email.',
    );
    expect(f.nativeElement.querySelector('button[type=submit]').disabled).toBe(false);
  });

  it('400 maps field errors on controls', () => {
    const f = setup();
    fillClient(f);
    submit(f);
    http.expectOne('/api/auth/register').flush(
      { status: 400, errors: [{ field: 'firstName', message: 'Nome non valido dal server' }] },
      { status: 400, statusText: 'B' },
    );
    f.detectChanges();
    const text = f.nativeElement.querySelector('#firstName-error').textContent;
    expect(text).toContain('Valore non valido');
    expect(text).not.toContain('server');
    expect(f.nativeElement.querySelector('.alert-error')).toBeNull();
  });

  it('400 on a FormGroup field (chefProfile) goes to the general alert', () => {
    const f = setup();
    fillClient(f);
    submit(f);
    http.expectOne('/api/auth/register').flush(
      { status: 400, errors: [{ field: 'chefProfile', message: 'chefProfile is required' }] },
      { status: 400, statusText: 'B' },
    );
    f.detectChanges();
    expect(f.nativeElement.querySelector('.alert-error').textContent).toContain(
      'chefProfile is required',
    );
  });

  it('400 with unknown field shows a general alert', () => {
    const f = setup();
    fillClient(f);
    submit(f);
    http.expectOne('/api/auth/register').flush(
      { status: 400, errors: [{ field: 'nope', message: 'Campo ignoto' }] },
      { status: 400, statusText: 'B' },
    );
    f.detectChanges();
    expect(f.nativeElement.querySelector('.alert-error').textContent).toContain('Campo ignoto');
  });

  it('400 without errors shows detail', () => {
    const f = setup();
    fillClient(f);
    submit(f);
    http.expectOne('/api/auth/register').flush(
      { status: 400, detail: 'Dettaglio' },
      { status: 400, statusText: 'B' },
    );
    f.detectChanges();
    expect(f.nativeElement.querySelector('.alert-error').textContent).toContain('Dettaglio');
  });

  it('500 shows the generic message', () => {
    const f = setup();
    fillClient(f);
    submit(f);
    http.expectOne('/api/auth/register').flush({}, { status: 500, statusText: 'E' });
    f.detectChanges();
    expect(f.nativeElement.querySelector('.alert-error').textContent).toContain(
      'Si è verificato un errore',
    );
  });
});
