import { expect, test } from '@playwright/test';

import { DEMO_ADMIN, linkFromEmail, pathOf, signIn, unique } from './helpers';

test('an invited colleague chooses a password from the e-mail and gets staff rights only', async ({ page, browser }) => {
  const email = `${unique('staff')}@e2e.example`;
  await signIn(page, DEMO_ADMIN);
  await page.getByRole('link', { name: 'Users' }).click();
  await page.getByRole('button', { name: 'Add user' }).click();
  await page.getByLabel('Full name').fill('Eka Invited');
  await page.getByLabel('E-mail').fill(email);
  await page.getByRole('button', { name: 'Send invitation', exact: true }).click();
  await expect(page.getByText(`Invitation sent to ${email}`)).toBeVisible();
  await expect(page.getByRole('row', { name: new RegExp(email) })).toContainText('Invited');

  const mail = await linkFromEmail(email);
  expect(mail.subject).toContain('invited');

  // The colleague opens the link in their own browser.
  const colleague = await (await browser.newContext()).newPage();
  await colleague.goto(pathOf(mail.link));
  await expect(colleague.getByRole('heading', { name: 'Welcome, Eka Invited' })).toBeVisible();
  await expect(colleague).toHaveURL(/\/set-password$/); // the token is gone from the address bar
  await colleague.locator('input[formcontrolname="password"]').fill('teh-manis-2026');
  await colleague.locator('input[formcontrolname="repeat"]').fill('teh-manis-2026');
  await colleague.getByRole('button', { name: 'Save and sign in' }).click();
  await expect(colleague.getByRole('heading', { name: /^Good (morning|afternoon|evening), Eka$/ })).toBeVisible();
  await expect(colleague).toHaveURL(/\/dashboard$/);

  // Staff: no user management, and the link is single-use.
  await expect(colleague.getByRole('link', { name: 'Users' })).toHaveCount(0);
  await colleague.goto('/users');
  await expect(colleague).toHaveURL(/\/dashboard$/);
  await colleague.goto(pathOf(mail.link));
  await expect(colleague.getByText('This link no longer works')).toBeVisible();

  await page.reload();
  await expect(page.getByRole('row', { name: new RegExp(email) })).toContainText('Active');
});

test('the session lives in HttpOnly cookies that scripts cannot read, and survives an expired access token', async ({ page, context }) => {
  await signIn(page, DEMO_ADMIN);
  const cookies = await context.cookies();
  expect(cookies.find((c) => c.name === 'erp_access')?.httpOnly).toBe(true);
  expect(cookies.find((c) => c.name === 'erp_refresh')?.httpOnly).toBe(true);
  const visible = await page.evaluate(() => document.cookie);
  expect(visible).not.toContain('erp_access');
  expect(visible).not.toContain('erp_refresh');
  expect(JSON.stringify(await page.evaluate(() => ({ ...localStorage })))).not.toMatch(/eyJ/); // no JWT stored

  // As if the 15-minute access token had expired: the app renews it with the refresh cookie.
  await context.clearCookies({ name: 'erp_access' });
  const [refresh, customers] = await Promise.all([
    page.waitForResponse('**/api/auth/refresh'),
    page.waitForResponse((r) => r.url().includes('/api/customers') && r.status() === 200),
    page.getByRole('link', { name: 'Customers' }).click(),
  ]);
  expect(refresh.status()).toBe(200);
  expect(customers.ok()).toBe(true);
  await expect(page.getByRole('heading', { name: 'Customers' })).toBeVisible();
  expect((await context.cookies()).some((c) => c.name === 'erp_access')).toBe(true);

  await page.getByRole('button', { name: 'Sign out' }).click();
  await expect(page).toHaveURL(/\/login$/);
  await page.goto('/dashboard');
  await expect(page).toHaveURL(/\/login$/);
});
