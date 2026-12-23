import { Page, Route } from '@playwright/test';

export type Role = 'CLIENTE' | 'CHEF' | 'ADMIN';

export interface MockOptions {
  /** Role returned by the login endpoint. */
  loginRole?: Role;
  /** Status returned by POST /api/auth/login (default 200). */
  loginStatus?: number;
  /** Status returned by POST /api/auth/register (default 201). */
  registerStatus?: number;
  registerBody?: unknown;
}

export interface MockState {
  registerBodies: unknown[];
  loginBodies: unknown[];
}

function user(role: Role) {
  return {
    id: 'u1',
    email: 'mario@example.com',
    firstName: 'Mario',
    lastName: 'Rossi',
    role,
    chefProfile:
      role === 'CHEF'
        ? { displayName: 'Chef Mario', city: 'Roma', status: 'PENDING_REVIEW' }
        : null,
    createdAt: '2026-01-01T00:00:00Z',
  };
}

const json = (route: Route, status: number, body: unknown) =>
  route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });

/** Mocks /api/* so the tests run without backend or MongoDB. Session is anonymous at startup. */
export async function mockApi(page: Page, options: MockOptions = {}): Promise<MockState> {
  const state: MockState = { registerBodies: [], loginBodies: [] };
  let loggedRole: Role | null = null;

  await page.route('**/api/**', async (route) => {
    const request = route.request();
    const path = new URL(request.url()).pathname;

    if (path === '/api/auth/refresh') {
      return loggedRole
        ? json(route, 200, {
            accessToken: 'token',
            tokenType: 'Bearer',
            expiresIn: 900,
            user: user(loggedRole),
          })
        : json(route, 401, { status: 401, title: 'Unauthorized' });
    }
    if (path === '/api/auth/register') {
      state.registerBodies.push(request.postDataJSON());
      const status = options.registerStatus ?? 201;
      return json(route, status, options.registerBody ?? (status === 201 ? user('CLIENTE') : { status }));
    }
    if (path === '/api/auth/login') {
      state.loginBodies.push(request.postDataJSON());
      const status = options.loginStatus ?? 200;
      if (status !== 200) {
        return json(route, status, { status, title: 'Error' });
      }
      loggedRole = options.loginRole ?? 'CLIENTE';
      return json(route, 200, {
        accessToken: 'token',
        tokenType: 'Bearer',
        expiresIn: 900,
        user: user(loggedRole),
      });
    }
    if (path === '/api/auth/logout') {
      loggedRole = null;
      return route.fulfill({ status: 204 });
    }
    return json(route, 404, { status: 404 });
  });

  return state;
}
