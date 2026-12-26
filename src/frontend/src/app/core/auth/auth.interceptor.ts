import { HttpErrorResponse, HttpHandlerFn, HttpInterceptorFn, HttpRequest } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, switchMap, throwError } from 'rxjs';
import { AuthService } from './auth.service';

function isApiRequest(req: HttpRequest<unknown>): boolean {
  return req.url.startsWith('/api/');
}

/** Auth endpoints (login, register, refresh, logout) never carry the access token. */
function isAuthUrl(req: HttpRequest<unknown>): boolean {
  return req.url.startsWith('/api/auth/');
}

function withToken(req: HttpRequest<unknown>, token: string | null): HttpRequest<unknown> {
  return token ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : req;
}

export const authInterceptor: HttpInterceptorFn = (req, next: HttpHandlerFn) => {
  const auth = inject(AuthService);
  const router = inject(Router);

  if (!isApiRequest(req) || isAuthUrl(req)) {
    return next(req);
  }

  return next(withToken(req, auth.accessToken())).pipe(
    catchError((error: unknown) => {
      const unauthorized = error instanceof HttpErrorResponse && error.status === 401;
      if (!unauthorized) {
        return throwError(() => error);
      }
      // One refresh attempt, then retry the original request once.
      const endSession = () => {
        auth.clearSession();
        void router.navigate(['/login'], { queryParams: { returnUrl: router.url } });
      };
      return auth.refresh().pipe(
        // Only a refresh rejected with 401/403 ends the session; transient errors
        // (status 0, 5xx, 429) are propagated and the session is kept.
        catchError((refreshError: unknown) => {
          if (
            refreshError instanceof HttpErrorResponse &&
            (refreshError.status === 401 || refreshError.status === 403)
          ) {
            endSession();
          }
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
