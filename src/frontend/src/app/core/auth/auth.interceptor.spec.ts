import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { AuthResponse } from '../models/auth.models';
import { authInterceptor } from './auth.interceptor';
import { AuthService } from './auth.service';

const authResponse = (token: string): AuthResponse => ({
  accessToken: token,
  tokenType: 'Bearer',
  expiresIn: 900,
  user: { id: '1', email: 'a@b.it', firstName: 'A', lastName: 'B', role: 'CLIENTE', createdAt: 'x' },
});
const unauthorized = { status: 401, statusText: 'Unauthorized' };

describe('authInterceptor', () => {
  let http: HttpClient;
  let ctrl: HttpTestingController;
  let auth: AuthService;
  let router: Router;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpClient);
    ctrl = TestBed.inject(HttpTestingController);
    auth = TestBed.inject(AuthService);
    router = TestBed.inject(Router);
    vi.spyOn(router, 'navigate').mockResolvedValue(true);
  });
  afterEach(() => ctrl.verify());

  function login(token = 'old') {
    auth.login({ email: 'a@b.it', password: 'x' }).subscribe();
    ctrl.expectOne('/api/auth/login').flush(authResponse(token));
  }

  it('adds Bearer header to API requests when a token exists', () => {
    login();
    http.get('/api/things').subscribe();
    const req = ctrl.expectOne('/api/things');
    expect(req.request.headers.get('Authorization')).toBe('Bearer old');
    req.flush({});
  });

  it('adds no header when anonymous', () => {
    http.get('/api/things').subscribe();
    const req = ctrl.expectOne('/api/things');
    expect(req.request.headers.has('Authorization')).toBe(false);
    req.flush({});
  });

  it('does not touch non-API requests', () => {
    login();
    http.get('/assets/x.json').subscribe();
    const req = ctrl.expectOne('/assets/x.json');
    expect(req.request.headers.has('Authorization')).toBe(false);
    req.flush({});
  });

  it('on 401 refreshes once and retries with the new token', () => {
    login();
    let body: unknown;
    http.get('/api/things').subscribe((b) => (body = b));
    ctrl.expectOne('/api/things').flush({}, unauthorized);
    ctrl.expectOne('/api/auth/refresh').flush(authResponse('fresh'));
    const retry = ctrl.expectOne('/api/things');
    expect(retry.request.headers.get('Authorization')).toBe('Bearer fresh');
    retry.flush({ ok: true });
    expect(body).toEqual({ ok: true });
  });

  it('parallel 401s trigger a single refresh', () => {
    login();
    http.get('/api/a').subscribe();
    http.get('/api/b').subscribe();
    ctrl.expectOne('/api/a').flush({}, unauthorized);
    ctrl.expectOne('/api/b').flush({}, unauthorized);
    ctrl.expectOne('/api/auth/refresh').flush(authResponse('fresh'));
    ctrl.expectOne('/api/a').flush({});
    ctrl.expectOne('/api/b').flush({});
  });

  it('if the retry fails again with 401 it does not loop', () => {
    login();
    let status = 0;
    http.get('/api/things').subscribe({ error: (e) => (status = e.status) });
    ctrl.expectOne('/api/things').flush({}, unauthorized);
    ctrl.expectOne('/api/auth/refresh').flush(authResponse('fresh'));
    ctrl.expectOne('/api/things').flush({}, unauthorized);
    ctrl.expectNone('/api/auth/refresh');
    expect(status).toBe(401);
    expect(auth.isAuthenticated()).toBe(false);
  });

  it('refresh ok, retry 500: the session is kept', () => {
    login();
    const navigate = vi.mocked(router.navigate);
    let status = 0;
    http.get('/api/things').subscribe({ error: (e) => (status = e.status) });
    ctrl.expectOne('/api/things').flush({}, unauthorized);
    ctrl.expectOne('/api/auth/refresh').flush(authResponse('fresh'));
    ctrl.expectOne('/api/things').flush({}, { status: 500, statusText: 'Err' });
    expect(status).toBe(500);
    expect(auth.isAuthenticated()).toBe(true);
    expect(navigate).not.toHaveBeenCalled();
  });

  it('when refresh fails clears the session and goes to /login', () => {
    login();
    const navigate = vi.mocked(router.navigate);
    let failed = false;
    http.get('/api/things').subscribe({ error: () => (failed = true) });
    ctrl.expectOne('/api/things').flush({}, unauthorized);
    ctrl.expectOne('/api/auth/refresh').flush({}, unauthorized);
    expect(failed).toBe(true);
    expect(auth.isAuthenticated()).toBe(false);
    expect(navigate).toHaveBeenCalledWith(['/login'], { queryParams: { returnUrl: router.url } });
  });

  it.each(['/api/auth/login', '/api/auth/register', '/api/auth/refresh', '/api/auth/logout'])(
    'does not refresh/retry on 401 from %s',
    (url) => {
      let status = 0;
      http.post(url, {}).subscribe({ error: (e) => (status = e.status) });
      ctrl.expectOne(url).flush({}, unauthorized);
      ctrl.expectNone('/api/auth/refresh');
      expect(status).toBe(401);
    },
  );

  it.each(['/api/auth/login', '/api/auth/register', '/api/auth/refresh', '/api/auth/logout'])(
    'never attaches the Bearer token to %s',
    (url) => {
      login();
      http.post(url, {}).subscribe();
      const req = ctrl.expectOne(url);
      expect(req.request.headers.has('Authorization')).toBe(false);
      req.flush({});
    },
  );

  it('keeps the Bearer token on /api/users/me', () => {
    login();
    http.get('/api/users/me').subscribe();
    const req = ctrl.expectOne('/api/users/me');
    expect(req.request.headers.get('Authorization')).toBe('Bearer old');
    req.flush({});
  });

  it('the refresh request sent after a 401 carries no Authorization header', () => {
    login();
    http.get('/api/things').subscribe();
    ctrl.expectOne('/api/things').flush({}, unauthorized);
    const refresh = ctrl.expectOne('/api/auth/refresh');
    expect(refresh.request.headers.has('Authorization')).toBe(false);
    refresh.flush(authResponse('fresh'));
    ctrl.expectOne('/api/things').flush({});
  });

  it.each([
    [0, 'network error'],
    [500, 'server error'],
    [429, 'too many requests'],
  ])('refresh failing with status %i (%s) keeps the session and propagates the error', (status) => {
    login();
    const navigate = vi.mocked(router.navigate);
    let received = -1;
    http.get('/api/things').subscribe({ error: (e) => (received = e.status) });
    ctrl.expectOne('/api/things').flush({}, unauthorized);
    ctrl.expectOne('/api/auth/refresh').flush({}, { status, statusText: 'Err' });
    expect(received).toBe(status);
    expect(auth.isAuthenticated()).toBe(true);
    expect(navigate).not.toHaveBeenCalled();
  });

  it('refresh failing with 403 clears the session', () => {
    login();
    http.get('/api/things').subscribe({ error: () => undefined });
    ctrl.expectOne('/api/things').flush({}, unauthorized);
    ctrl.expectOne('/api/auth/refresh').flush({}, { status: 403, statusText: 'Forbidden' });
    expect(auth.isAuthenticated()).toBe(false);
    expect(vi.mocked(router.navigate)).toHaveBeenCalled();
  });

  it('does not refresh on non-401 errors', () => {
    let status = 0;
    http.get('/api/things').subscribe({ error: (e) => (status = e.status) });
    ctrl.expectOne('/api/things').flush({}, { status: 500, statusText: 'Err' });
    ctrl.expectNone('/api/auth/refresh');
    expect(status).toBe(500);
  });
});
