import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { LoginPage, loginErrorMessage, safeReturnUrl } from './login.page';

describe('loginErrorMessage', () => {
  it('maps statuses', () => {
    expect(loginErrorMessage(401)).toBe('Email o password non corretti.');
    expect(loginErrorMessage(403)).toContain('disabilitato');
    expect(loginErrorMessage(429)).toContain('Troppi tentativi');
    expect(loginErrorMessage(500)).toBe('Si è verificato un errore. Riprova più tardi.');
    expect(loginErrorMessage(0)).toBe('Si è verificato un errore. Riprova più tardi.');
  });
  it('401 message is generic (does not reveal whether the email exists)', () => {
    expect(loginErrorMessage(401)).not.toMatch(/esiste|non registrat|utente/i);
  });
});

describe('safeReturnUrl', () => {
  it.each([
    ['//evil.com'], ['https://evil.com'], ['http://evil.com/x'], ['javascript:alert(1)'],
    ['evil.com'], ['/\\evil.com'], ['\\evil.com'], ['/a\\b'], [''], [null], [undefined],
  ])('rejects %s', (url) => expect(safeReturnUrl(url as string | null | undefined)).toBeNull());

  it.each([['/percorso'], ['/chef/dashboard?x=1'], ['/']])('accepts %s', (url) =>
    expect(safeReturnUrl(url)).toBe(url),
  );
});

describe('LoginPage', () => {
  let http: HttpTestingController;
  let router: Router;

  function setup(inputs: Record<string, string> = {}) {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    const fixture = TestBed.createComponent(LoginPage);
    for (const [k, v] of Object.entries(inputs)) fixture.componentRef.setInput(k, v);
    fixture.detectChanges();
    return fixture;
  }
  const fill = (el: HTMLElement, email: string, password: string) => {
    const set = (id: string, v: string) => {
      const i = el.querySelector<HTMLInputElement>('#' + id)!;
      i.value = v;
      i.dispatchEvent(new Event('input'));
    };
    set('email', email);
    set('password', password);
  };
  const user = (role: string) => ({
    accessToken: 't', tokenType: 'Bearer', expiresIn: 1,
    user: { id: '1', email: 'a@b.it', firstName: 'A', lastName: 'B', role, createdAt: 'x' },
  });

  it('shows the registered banner with registered=1', () => {
    const f = setup({ registered: '1' });
    expect(f.nativeElement.querySelector('.alert-success')).not.toBeNull();
  });

  it('no banner by default', () => {
    const f = setup();
    expect(f.nativeElement.querySelector('.alert-success')).toBeNull();
  });

  it('does not call the API when the form is invalid', () => {
    const f = setup();
    f.nativeElement.querySelector('form').dispatchEvent(new Event('submit'));
    f.detectChanges();
    http.expectNone('/api/auth/login');
    expect(f.nativeElement.querySelector('.field-error')).not.toBeNull();
  });

  it('navigates to the safe returnUrl after login', () => {
    const f = setup({ returnUrl: '/abc' });
    const nav = vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);
    fill(f.nativeElement, 'a@b.it', 'pw');
    f.nativeElement.querySelector('form').dispatchEvent(new Event('submit'));
    http.expectOne('/api/auth/login').flush(user('CLIENTE'));
    expect(nav).toHaveBeenCalledWith('/abc');
  });

  it('ignores an unsafe returnUrl and goes to the role home', () => {
    const f = setup({ returnUrl: '//evil.com' });
    const nav = vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);
    fill(f.nativeElement, 'a@b.it', 'pw');
    f.nativeElement.querySelector('form').dispatchEvent(new Event('submit'));
    http.expectOne('/api/auth/login').flush(user('CHEF'));
    expect(nav).toHaveBeenCalledWith('/chef/dashboard');
  });

  it('shows the generic message on 401 and re-enables the button', () => {
    const f = setup();
    fill(f.nativeElement, 'a@b.it', 'pw');
    f.nativeElement.querySelector('form').dispatchEvent(new Event('submit'));
    http.expectOne('/api/auth/login').flush({}, { status: 401, statusText: 'U' });
    f.detectChanges();
    expect(f.nativeElement.querySelector('.alert-error').textContent).toContain(
      'Email o password non corretti.',
    );
    expect(f.nativeElement.querySelector('button[type=submit]').disabled).toBe(false);
  });
});
