import { Page, expect, test } from '@playwright/test';

import { DEMO_ADMIN, PLATFORM_ADMIN, linkFromEmail, pathOf, signIn } from './helpers';

const OUT = '../docs/screenshots';
const shot = (page: Page, name: string) => page.screenshot({ path: `${OUT}/${name}.png` });

test('README screenshots', async ({ page, browser }) => {
  await page.goto('/login');
  await expect(page.getByRole('button', { name: 'Sign in' })).toBeVisible();
  await shot(page, 'login');

  await signIn(page, DEMO_ADMIN);
  await expect(page.locator('.stat-label').first()).toBeVisible();
  await shot(page, 'dashboard');

  await page.getByRole('link', { name: 'Invoices' }).click();
  await expect(page.getByRole('link', { name: /INV-/ }).first()).toBeVisible();
  await shot(page, 'invoices');
  await page.getByRole('link', { name: /INV-/ }).first().click();
  await expect(page.getByRole('button', { name: 'Download PDF' })).toBeVisible();
  await shot(page, 'invoice-detail');

  await page.goto('/invoices/new');
  await page.locator('select[formcontrolname="customerId"]').selectOption({ index: 1 });
  await page.getByLabel('Product').selectOption({ index: 1 });
  await page.getByLabel('Quantity').fill('2');
  await page.getByRole('button', { name: 'Add line' }).click();
  await page.getByLabel('Product').nth(1).selectOption({ index: 3 });
  await shot(page, 'invoice-new');

  const phone = await (await browser.newContext({ viewport: { width: 390, height: 844 }, deviceScaleFactor: 2,
    storageState: await page.context().storageState() })).newPage();
  await phone.goto('/dashboard');
  await expect(phone.locator('.stat-label').first()).toBeVisible();
  await phone.screenshot({ path: `${OUT}/mobile.png` });
  await phone.context().close();

  await page.getByRole('link', { name: 'Products' }).click();
  await expect(page.getByRole('cell', { name: 'CB-HD' })).toBeVisible();
  await shot(page, 'products');

  const email = 'dewi.lestari@tokomaju.example';
  await page.getByRole('link', { name: 'Users' }).click();
  await page.getByRole('button', { name: 'Add user' }).click();
  await page.getByLabel('Full name').fill('Dewi Lestari');
  await page.getByLabel('E-mail').fill(email);
  await page.getByRole('button', { name: 'Send invitation', exact: true }).click();
  await expect(page.getByText(`Invitation sent to ${email}`)).toBeVisible();
  await shot(page, 'users');

  const invited = await (await browser.newContext({ viewport: { width: 1280, height: 800 } })).newPage();
  await invited.goto(pathOf((await linkFromEmail(email)).link));
  await expect(invited.getByRole('heading', { name: 'Welcome, Dewi Lestari' })).toBeVisible();
  await shot(invited, 'set-password');

  await page.getByRole('link', { name: 'Activity' }).click();
  await expect(page.getByText('Login succeeded').first()).toBeVisible();
  await shot(page, 'activity');
  await page.getByRole('button', { name: 'Sign out' }).click();

  await signIn(page, PLATFORM_ADMIN);
  for (const [company, admin, mail] of [
    ['CV Sumber Rejeki', 'Budi Santoso', 'budi@sumberrejeki.example'],
    ['PT Nusantara Logistik', 'Rina Wijaya', 'rina@nusantaralogistik.example'],
  ]) {
    await page.getByRole('button', { name: 'Onboard company' }).click();
    await page.getByLabel('Company name').fill(company);
    await page.getByLabel("Admin's full name").fill(admin);
    await page.getByLabel("Admin's e-mail").fill(mail);
    await page.getByRole('button', { name: 'Create company' }).click();
    await expect(page.getByText(`${mail} has been sent an invitation`)).toBeVisible();
  }
  await shot(page, 'platform');
});

test('Grafana dashboard', async ({ page }) => {
  test.skip(!process.env['GRAFANA_URL'], 'set GRAFANA_URL to include it');
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto(`${process.env['GRAFANA_URL']}/d/erp/mini-erp?orgId=1&from=now-5m&to=now&kiosk`);
  await expect(page.getByText('Latency p50 / p95 / p99')).toBeVisible();
  await page.waitForTimeout(4000); // let the panels draw
  await shot(page, 'grafana');
});
