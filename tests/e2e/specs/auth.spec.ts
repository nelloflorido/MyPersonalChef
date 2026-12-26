import { Page, expect, test } from '@playwright/test';
import { mockApi } from './mock-api';

async function fillCommon(page: Page) {
  await page.getByLabel('Nome', { exact: true }).fill('Mario');
  await page.getByLabel('Cognome').fill('Rossi');
  await page.getByLabel('Email').fill('mario@example.com');
  await page.getByLabel('Password', { exact: true }).fill('abcdefghi1');
  await page.getByLabel('Conferma password').fill('abcdefghi1');
  await page.getByLabel('Ho letto e accetto l\'informativa sulla privacy.').check();
}

test('client registration -> /login with banner -> login -> home', async ({ page }) => {
  const state = await mockApi(page, { loginRole: 'CLIENTE' });
  await page.goto('/registrazione');
  await fillCommon(page);
  await page.getByRole('button', { name: 'Crea account' }).click();

  await expect(page).toHaveURL(/\/login\?registered=1$/);
  await expect(page.getByRole('status')).toContainText('Registrazione completata');
  expect(state.registerBodies).toHaveLength(1);
  expect(state.registerBodies[0]).toMatchObject({ role: 'CLIENTE', email: 'mario@example.com' });
  expect(state.registerBodies[0]).not.toHaveProperty('chefProfile');

  await page.getByLabel('Email').fill('mario@example.com');
  await page.getByLabel('Password').fill('abcdefghi1');
  await page.getByRole('button', { name: 'Accedi' }).click();

  await expect(page).toHaveURL(/\/$/);
  await expect(page.getByRole('heading', { name: 'Ciao Mario' })).toBeVisible();
});

test('chef registration with extra fields -> login -> /chef/dashboard', async ({ page }) => {
  const state = await mockApi(page, { loginRole: 'CHEF' });
  await page.goto('/registrazione');
  await page.getByText('Sono uno chef').click();
  await fillCommon(page);
  await page.getByLabel('Nome d\'arte').fill('Chef Mario');
  await page.getByLabel('Città').fill('Roma');
  await page.getByLabel('Bio').fill('Cucina romana tradizionale');
  const cuisines = page.locator('#cuisines');
  await cuisines.fill('italiana');
  await cuisines.press('Enter');
  await cuisines.fill('vegana');
  await cuisines.press(',');
  await expect(page.locator('.chip')).toHaveCount(2);
  await page.getByRole('button', { name: 'Crea account' }).click();

  await expect(page).toHaveURL(/\/login\?registered=1$/);
  expect(state.registerBodies[0]).toMatchObject({
    role: 'CHEF',
    chefProfile: {
      displayName: 'Chef Mario',
      city: 'Roma',
      bio: 'Cucina romana tradizionale',
      cuisines: ['italiana', 'vegana'],
    },
  });

  await page.getByLabel('Email').fill('mario@example.com');
  await page.getByLabel('Password').fill('abcdefghi1');
  await page.getByRole('button', { name: 'Accedi' }).click();

  await expect(page).toHaveURL(/\/chef\/dashboard$/);
  await expect(page.getByRole('heading', { name: 'Dashboard chef' })).toBeVisible();
});

test('wrong credentials show a generic message', async ({ page }) => {
  await mockApi(page, { loginStatus: 401 });
  await page.goto('/login');
  await page.getByLabel('Email').fill('mario@example.com');
  await page.getByLabel('Password').fill('sbagliata123');
  await page.getByRole('button', { name: 'Accedi' }).click();

  await expect(page.getByRole('alert')).toHaveText('Email o password non corretti.');
  await expect(page).toHaveURL(/\/login/);
});

test('email already in use (409) is shown on the email field', async ({ page }) => {
  await mockApi(page, { registerStatus: 409 });
  await page.goto('/registrazione');
  await fillCommon(page);
  await page.getByRole('button', { name: 'Crea account' }).click();

  await expect(page.locator('#email-error')).toHaveText('Esiste già un account con questa email.');
  await expect(page.getByLabel('Email')).toHaveAttribute('aria-invalid', 'true');
  await expect(page).toHaveURL(/\/registrazione/);
});

test('client validation: weak password and mismatched confirmation', async ({ page }) => {
  const state = await mockApi(page);
  await page.goto('/registrazione');
  await page.getByLabel('Password', { exact: true }).fill('corta1');
  await page.getByLabel('Conferma password').fill('diversa');
  await page.getByRole('button', { name: 'Crea account' }).click();

  await expect(page.locator('#password-error')).toContainText('almeno 10 caratteri');
  await expect(page.locator('#confirmPassword-error')).toHaveText('Le password non coincidono.');
  expect(state.registerBodies).toHaveLength(0);
});

test('a client opening /chef/dashboard is redirected to /', async ({ page }) => {
  await mockApi(page, { loginRole: 'CLIENTE' });
  await page.goto('/login');
  await page.getByLabel('Email').fill('mario@example.com');
  await page.getByLabel('Password').fill('abcdefghi1');
  await page.getByRole('button', { name: 'Accedi' }).click();
  await expect(page).toHaveURL(/\/$/);

  await page.goto('/chef/dashboard');
  await expect(page).toHaveURL(/\/$/);
  await expect(page.getByRole('heading', { name: 'Dashboard chef' })).toHaveCount(0);
});

test('anonymous user on / goes to /login with returnUrl', async ({ page }) => {
  await mockApi(page);
  await page.goto('/');
  await expect(page).toHaveURL(/\/login\?returnUrl=%2F$/);
});

test('anonymous user on /chef/dashboard goes to /login with returnUrl and returns there after login', async ({ page }) => {
  await mockApi(page, { loginRole: 'CHEF' });
  await page.goto('/chef/dashboard');
  await expect(page).toHaveURL(/\/login\?returnUrl=%2Fchef%2Fdashboard$/);
  await page.getByLabel('Email').fill('mario@example.com');
  await page.getByLabel('Password').fill('abcdefghi1');
  await page.getByRole('button', { name: 'Accedi' }).click();
  await expect(page).toHaveURL(/\/chef\/dashboard$/);
});

test('malicious returnUrl (//evil.com) is ignored after login', async ({ page }) => {
  await mockApi(page, { loginRole: 'CLIENTE' });
  await page.goto('/login?returnUrl=%2F%2Fevil.com');
  await page.getByLabel('Email').fill('mario@example.com');
  await page.getByLabel('Password').fill('abcdefghi1');
  await page.getByRole('button', { name: 'Accedi' }).click();
  await expect(page).toHaveURL(/localhost:4200\/$/);
});

test('an admin after login lands on /admin without redirect loops', async ({ page }) => {
  await mockApi(page, { loginRole: 'ADMIN' });
  await page.goto('/login');
  await page.getByLabel('Email').fill('admin@example.com');
  await page.getByLabel('Password').fill('abcdefghi1');
  await page.getByRole('button', { name: 'Accedi' }).click();
  await expect(page).toHaveURL(/\/admin$/);
  await expect(page.getByRole('heading', { name: 'Area amministrazione' })).toBeVisible();

  await page.goto('/');
  await expect(page).toHaveURL(/\/admin$/);
});
