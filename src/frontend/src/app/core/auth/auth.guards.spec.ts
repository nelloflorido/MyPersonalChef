import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import {
  ActivatedRouteSnapshot,
  CanActivateFn,
  Router,
  RouterStateSnapshot,
  UrlTree,
  provideRouter,
} from '@angular/router';
import { ResponseRole } from '../models/auth.models';
import { routes } from '../../app.routes';
import { authGuard, guestGuard, roleGuard } from './auth.guards';
import { AuthService } from './auth.service';

describe('auth guards', () => {
  const role = signal<ResponseRole | null>(null);
  let router: Router;

  beforeEach(() => {
    role.set(null);
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        {
          provide: AuthService,
          useValue: {
            isAuthenticated: () => role() !== null,
            role: () => role(),
            homeFor: (r: ResponseRole | null) =>
              r === 'CHEF' ? '/chef/dashboard' : r === 'ADMIN' ? '/admin' : '/',
          },
        },
      ],
    });
    router = TestBed.inject(Router);
  });

  function run(guard: CanActivateFn, url = '/target') {
    return TestBed.runInInjectionContext(() =>
      guard({} as ActivatedRouteSnapshot, { url } as RouterStateSnapshot),
    );
  }
  const asUrl = (r: unknown) => router.serializeUrl(r as UrlTree);

  describe('authGuard', () => {
    it('redirects anonymous to /login with returnUrl', () => {
      expect(asUrl(run(authGuard, '/chef/x?y=1'))).toBe('/login?returnUrl=%2Fchef%2Fx%3Fy%3D1');
    });
    it('allows authenticated', () => {
      role.set('CLIENTE');
      expect(run(authGuard)).toBe(true);
    });
  });

  describe('roleGuard', () => {
    it('redirects anonymous to /login with returnUrl', () => {
      expect(asUrl(run(roleGuard('CLIENTE'), '/'))).toBe('/login?returnUrl=%2F');
    });
    it('allows matching role', () => {
      role.set('CHEF');
      expect(run(roleGuard('CHEF'))).toBe(true);
    });
    it('sends a CLIENTE away from the chef area to /', () => {
      role.set('CLIENTE');
      expect(asUrl(run(roleGuard('CHEF'), '/chef/dashboard'))).toBe('/');
    });
    it('sends a CHEF away from the client home to the dashboard', () => {
      role.set('CHEF');
      expect(asUrl(run(roleGuard('CLIENTE'), '/'))).toBe('/chef/dashboard');
    });
    it('does not let ADMIN into chef area', () => {
      role.set('ADMIN');
      expect(asUrl(run(roleGuard('CHEF')))).toBe('/admin');
    });
  });

  describe('redirect chain (real routes)', () => {
    /** Follows guard redirects from a start URL until a route allows it. */
    function settle(start: string): string {
      let url = start;
      for (let hop = 0; hop < 6; hop++) {
        const path = url.replace(/^\//, '').split('?')[0];
        const route = routes.find((r) => r.path === path);
        if (!route) {
          url = '/';
          continue;
        }
        let redirected: string | null = null;
        for (const guard of route.canActivate ?? []) {
          const result = run(guard as CanActivateFn, url);
          if (result !== true) {
            redirected = asUrl(result);
            break;
          }
        }
        if (redirected === null) {
          return url;
        }
        url = redirected;
      }
      throw new Error(`redirect loop starting at ${start}`);
    }

    const expectedHome: Record<ResponseRole, string> = {
      CLIENTE: '/',
      CHEF: '/chef/dashboard',
      ADMIN: '/admin',
    };

    it.each(['CLIENTE', 'CHEF', 'ADMIN'] as ResponseRole[])(
      'every start URL settles on the home of %s',
      (r) => {
        role.set(r);
        for (const start of ['/', '/chef/dashboard', '/admin', '/login', '/registrazione']) {
          expect(settle(start)).toBe(expectedHome[r]);
        }
      },
    );

    it('anonymous users settle on /login', () => {
      expect(settle('/')).toMatch(/^\/login/);
    });
  });

  describe('guestGuard', () => {
    it('allows anonymous', () => {
      expect(run(guestGuard)).toBe(true);
    });
    it('redirects authenticated users to their home', () => {
      role.set('CHEF');
      expect(asUrl(run(guestGuard))).toBe('/chef/dashboard');
      role.set('CLIENTE');
      expect(asUrl(run(guestGuard))).toBe('/');
    });
  });
});
