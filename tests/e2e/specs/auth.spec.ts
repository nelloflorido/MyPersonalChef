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

test('registrazione cliente -> /login con banner -> login -> home', async ({ page }) => {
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

test('registrazione chef con campi extra -> login -> /chef/dashboard', async ({ page }) => {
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

test('credenziali errate mostrano un messaggio generico', async ({ page }) => {
  await mockApi(page, { loginStatus: 401 });
  await page.goto('/login');
  await page.getByLabel('Email').fill('mario@example.com');
  await page.getByLabel('Password').fill('sbagliata123');
  await page.getByRole('button', { name: 'Accedi' }).click();

  await expect(page.getByRole('alert')).toHaveText('Email o password non corretti.');
  await expect(page).toHaveURL(/\/login/);
});

test('email gia usata (409) mostrata sul campo email', async ({ page }) => {
  await mockApi(page, { registerStatus: 409 });
  await page.goto('/registrazione');
  await fillCommon(page);
  await page.getByRole('button', { name: 'Crea account' }).click();

  await expect(page.locator('#email-error')).toHaveText('Esiste già un account con questa email.');
  await expect(page.getByLabel('Email')).toHaveAttribute('aria-invalid', 'true');
  await expect(page).toHaveURL(/\/registrazione/);
});

test('validazione client: password debole e conferma diversa', async ({ page }) => {
  const state = await mockApi(page);
  await page.goto('/registrazione');
  await page.getByLabel('Password', { exact: true }).fill('corta1');
  await page.getByLabel('Conferma password').fill('diversa');
  await page.getByRole('button', { name: 'Crea account' }).click();

  await expect(page.locator('#password-error')).toContainText('almeno 10 caratteri');
  await expect(page.locator('#confirmPassword-error')).toHaveText('Le password non coincidono.');
  expect(state.registerBodies).toHaveLength(0);
});

test('un cliente che apre /chef/dashboard viene reindirizzato a /', async ({ page }) => {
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

test('anonimo su / va a /login con returnUrl', async ({ page }) => {
  await mockApi(page);
  await page.goto('/');
  await expect(page).toHaveURL(/\/login\?returnUrl=%2F$/);
});

test('anonimo su /chef/dashboard va a /login con returnUrl e dopo il login ritorna li', async ({ page }) => {
  await mockApi(page, { loginRole: 'CHEF' });
  await page.goto('/chef/dashboard');
  await expect(page).toHaveURL(/\/login\?returnUrl=%2Fchef%2Fdashboard$/);
  await page.getByLabel('Email').fill('mario@example.com');
  await page.getByLabel('Password').fill('abcdefghi1');
  await page.getByRole('button', { name: 'Accedi' }).click();
  await expect(page).toHaveURL(/\/chef\/dashboard$/);
});

test('returnUrl malevolo (//evil.com) viene ignorato dopo il login', async ({ page }) => {
  await mockApi(page, { loginRole: 'CLIENTE' });
  await page.goto('/login?returnUrl=%2F%2Fevil.com');
  await page.getByLabel('Email').fill('mario@example.com');
  await page.getByLabel('Password').fill('abcdefghi1');
  await page.getByRole('button', { name: 'Accedi' }).click();
  await expect(page).toHaveURL(/localhost:4200\/$/);
});

test('un admin dopo il login arriva su /admin senza loop di redirect', async ({ page }) => {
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
