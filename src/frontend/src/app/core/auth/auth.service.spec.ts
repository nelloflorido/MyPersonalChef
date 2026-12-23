import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { AuthResponse } from '../models/auth.models';
import { AuthService } from './auth.service';

function authResponse(role: 'CLIENTE' | 'CHEF' | 'ADMIN' = 'CLIENTE', token = 'tok'): AuthResponse {
  return {
    accessToken: token,
    tokenType: 'Bearer',
    expiresIn: 900,
    user: { id: '1', email: 'a@b.it', firstName: 'A', lastName: 'B', role, createdAt: '2026-01-01' },
  };
}

describe('AuthService', () => {
  let service: AuthService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('starts anonymous', () => {
    expect(service.isAuthenticated()).toBe(false);
    expect(service.role()).toBeNull();
    expect(service.accessToken()).toBeNull();
  });

  it('login stores token and user', () => {
    service.login({ email: 'a@b.it', password: 'x' }).subscribe();
    const req = http.expectOne('/api/auth/login');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ email: 'a@b.it', password: 'x' });
    req.flush(authResponse('CHEF'));
    expect(service.isAuthenticated()).toBe(true);
    expect(service.role()).toBe('CHEF');
    expect(service.accessToken()).toBe('tok');
  });

  it('failed login leaves session empty', () => {
    let status = 0;
    service.login({ email: 'a@b.it', password: 'x' }).subscribe({ error: (e) => (status = e.status) });
    http.expectOne('/api/auth/login').flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(status).toBe(401);
    expect(service.isAuthenticated()).toBe(false);
  });

  it('register posts the request and does not log in', () => {
    service
      .register({
        email: 'a@b.it', password: 'abcdefghi1', firstName: 'A', lastName: 'B',
        role: 'CLIENTE', privacyAccepted: true,
      })
      .subscribe();
    const req = http.expectOne('/api/auth/register');
    expect(req.request.method).toBe('POST');
    req.flush(authResponse().user);
    expect(service.isAuthenticated()).toBe(false);
  });

  it('restoreSession succeeds with the cookie', () => {
    let result: AuthResponse | null = null;
    service.restoreSession().subscribe((r) => (result = r));
    http.expectOne('/api/auth/refresh').flush(authResponse());
    expect(result).not.toBeNull();
    expect(service.isAuthenticated()).toBe(true);
  });

  it('restoreSession resolves to null on failure and never errors', () => {
    let result: AuthResponse | null | undefined;
    service.restoreSession().subscribe((r) => (result = r));
    http.expectOne('/api/auth/refresh').flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(result).toBeNull();
    expect(service.isAuthenticated()).toBe(false);
  });

  it('concurrent refresh calls share a single request', () => {
    const results: string[] = [];
    service.refresh().subscribe((r) => results.push(r.accessToken));
    service.refresh().subscribe((r) => results.push(r.accessToken));
    http.expectOne('/api/auth/refresh').flush(authResponse('CLIENTE', 'new'));
    expect(results).toEqual(['new', 'new']);
  });

  it('a new refresh is issued after the previous completed', () => {
    service.refresh().subscribe();
    http.expectOne('/api/auth/refresh').flush(authResponse());
    service.refresh().subscribe();
    http.expectOne('/api/auth/refresh').flush(authResponse());
  });

  it('logout clears the session even if the server fails', () => {
    service.login({ email: 'a@b.it', password: 'x' }).subscribe();
    http.expectOne('/api/auth/login').flush(authResponse());
    service.logout().subscribe();
    http.expectOne('/api/auth/logout').flush({}, { status: 500, statusText: 'Err' });
    expect(service.isAuthenticated()).toBe(false);
    expect(service.accessToken()).toBeNull();
  });

  it('homeFor maps roles', () => {
    expect(service.homeFor('CHEF')).toBe('/chef/dashboard');
    expect(service.homeFor('CLIENTE')).toBe('/');
    expect(service.homeFor('ADMIN')).toBe('/admin');
    expect(service.homeFor(null)).toBe('/');
  });

  it('never persists the token in web storage', () => {
    service.login({ email: 'a@b.it', password: 'x' }).subscribe();
    http.expectOne('/api/auth/login').flush(authResponse('CLIENTE', 'secret-token-xyz'));
    expect(JSON.stringify({ ...localStorage })).not.toContain('secret-token-xyz');
    expect(JSON.stringify({ ...sessionStorage })).not.toContain('secret-token-xyz');
  });
});
