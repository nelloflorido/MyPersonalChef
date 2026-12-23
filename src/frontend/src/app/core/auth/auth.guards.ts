import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { ResponseRole } from '../models/auth.models';
import { AuthService } from './auth.service';

/** Requires an authenticated user, otherwise redirects to /login keeping the target URL. */
export const authGuard: CanActivateFn = (_route, state) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return (
    auth.isAuthenticated() ||
    router.createUrlTree(['/login'], { queryParams: { returnUrl: state.url } })
  );
};

/** Requires a specific role; other roles are sent to their own home. */
export const roleGuard =
  (role: ResponseRole): CanActivateFn =>
  (_route, state) => {
    const auth = inject(AuthService);
    const router = inject(Router);
    if (!auth.isAuthenticated()) {
      return router.createUrlTree(['/login'], { queryParams: { returnUrl: state.url } });
    }
    return auth.role() === role || router.createUrlTree([auth.homeFor(auth.role())]);
  };

/** Only for anonymous users (login, register): authenticated users go to their home. */
export const guestGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return !auth.isAuthenticated() || router.createUrlTree([auth.homeFor(auth.role())]);
};
