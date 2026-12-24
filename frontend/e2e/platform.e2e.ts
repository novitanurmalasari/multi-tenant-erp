import { expect, test } from '@playwright/test';

import { PLATFORM_ADMIN, linkFromEmail, signIn, unique } from './helpers';

test('the platform admin onboards a company, whose admin is invited by e-mail, and can suspend it', async ({ page }) => {
  const company = unique('E2E Company');
  const adminEmail = `${unique('owner')}@e2e.example`;
  await signIn(page, PLATFORM_ADMIN);
  await expect(page.getByRole('heading', { name: 'Companies' })).toBeVisible();

  await page.getByRole('button', { name: 'Onboard company' }).click();
  await page.getByLabel('Company name').fill(company);
  await page.getByLabel("Admin's full name").fill('Owner E2E');
  await page.getByLabel("Admin's e-mail").fill(adminEmail);
  await page.getByRole('button', { name: 'Create company' }).click();
  await expect(page.getByText(`${adminEmail} has been sent an invitation`)).toBeVisible();

  const row = page.getByRole('row', { name: new RegExp(company) });
  await expect(row).toContainText('Active');
  await expect(row).toContainText('up to date');
  expect((await linkFromEmail(adminEmail)).subject).toContain(company);

  await row.getByRole('button', { name: 'Suspend' }).click();
  await expect(row).toContainText('Suspended');
  await expect(row.getByRole('button', { name: 'Delete' })).toBeVisible();
});
