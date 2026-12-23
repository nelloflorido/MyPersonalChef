import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable, catchError, finalize, of, shareReplay, tap } from 'rxjs';
import {
  AuthResponse,
  LoginRequest,
  RegisterRequest,
  UserResponse,
  ResponseRole,
} from '../models/auth.models';

const API = '/api';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);

  /** The access token lives in memory only: never persisted in web storage. */
  private readonly _accessToken = signal<string | null>(null);
  private readonly _currentUser = signal<UserResponse | null>(null);

  readonly accessToken = this._accessToken.asReadonly();
  readonly currentUser = this._currentUser.asReadonly();
  readonly isAuthenticated = computed(() => this._currentUser() !== null);
  readonly role = computed<ResponseRole | null>(() => this._currentUser()?.role ?? null);

  private refreshInFlight$: Observable<AuthResponse> | null = null;

  register(request: RegisterRequest): Observable<UserResponse> {
    return this.http.post<UserResponse>(`${API}/auth/register`, request);
  }

  login(request: LoginRequest): Observable<AuthResponse> {
    return this.http
      .post<AuthResponse>(`${API}/auth/login`, request)
      .pipe(tap((res) => this.setSession(res)));
  }

  /** Refreshes the session using the HttpOnly cookie. Concurrent calls share one request. */
  refresh(): Observable<AuthResponse> {
    if (!this.refreshInFlight$) {
      this.refreshInFlight$ = this.http.post<AuthResponse>(`${API}/auth/refresh`, null).pipe(
        tap((res) => this.setSession(res)),
        finalize(() => (this.refreshInFlight$ = null)),
        shareReplay({ bufferSize: 1, refCount: false }),
      );
    }
    return this.refreshInFlight$;
  }

  /** Used at startup: never fails, resolves to the user or null. */
  restoreSession(): Observable<AuthResponse | null> {
    return this.refresh().pipe(
      catchError(() => {
        this.clearSession();
        return of(null);
      }),
    );
  }

  logout(): Observable<void> {
    return this.http.post<void>(`${API}/auth/logout`, null).pipe(
      catchError(() => of(undefined)),
      finalize(() => this.clearSession()),
    );
  }

  clearSession(): void {
    this._accessToken.set(null);
    this._currentUser.set(null);
  }

  /** Default landing route for a role. */
  homeFor(role: ResponseRole | null): string {
    switch (role) {
      case 'CHEF':
        return '/chef/dashboard';
      case 'ADMIN':
        return '/admin';
      default:
        return '/';
    }
  }

  private setSession(res: AuthResponse): void {
    this._accessToken.set(res.accessToken);
    this._currentUser.set(res.user);
  }
}
