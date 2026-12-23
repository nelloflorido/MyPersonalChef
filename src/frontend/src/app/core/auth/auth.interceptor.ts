import { HttpErrorResponse, HttpHandlerFn, HttpInterceptorFn, HttpRequest } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, switchMap, throwError } from 'rxjs';
import { AuthService } from './auth.service';

const PUBLIC_AUTH_URLS = ['/api/auth/login', '/api/auth/register', '/api/auth/refresh'];

function isApiRequest(req: HttpRequest<unknown>): boolean {
  return req.url.startsWith('/api/');
}

function isPublicAuthUrl(req: HttpRequest<unknown>): boolean {
  return PUBLIC_AUTH_URLS.some((url) => req.url.startsWith(url));
}

function withToken(req: HttpRequest<unknown>, token: string | null): HttpRequest<unknown> {
  return token ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : req;
}

export const authInterceptor: HttpInterceptorFn = (req, next: HttpHandlerFn) => {
  const auth = inject(AuthService);
  const router = inject(Router);

  if (!isApiRequest(req)) {
    return next(req);
  }

  return next(withToken(req, auth.accessToken())).pipe(
    catchError((error: unknown) => {
      const unauthorized = error instanceof HttpErrorResponse && error.status === 401;
      if (!unauthorized || isPublicAuthUrl(req)) {
        return throwError(() => error);
      }
      // One refresh attempt, then retry the original request once.
      const endSession = () => {
        auth.clearSession();
        void router.navigate(['/login'], { queryParams: { returnUrl: router.url } });
      };
      return auth.refresh().pipe(
        // Only a failed refresh ends the session here.
        catchError((refreshError: unknown) => {
          endSession();
          return throwError(() => refreshError);
        }),
        switchMap((res) =>
          next(withToken(req, res.accessToken)).pipe(
            catchError((retryError: unknown) => {
              // Deliberate choice: a 401 even with a freshly refreshed token means the
              // session is unusable, so we log out. Other errors (403, 500, network)
              // are passed through and the session is kept.
              if (retryError instanceof HttpErrorResponse && retryError.status === 401) {
                endSession();
              }
              return throwError(() => retryError);
            }),
          ),
        ),
      );
    }),
  );
};
