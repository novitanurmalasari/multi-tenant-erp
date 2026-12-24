import { expect, test } from '@playwright/test';
import { readFileSync } from 'node:fs';

import { DEMO_ADMIN, signIn, unique } from './helpers';

test('an admin creates a product, invoices it, issues it, sees the stock drop and downloads the PDF', async ({ page }) => {
  const sku = unique('E2E').toUpperCase();
  await signIn(page, DEMO_ADMIN);

  await page.getByRole('link', { name: 'Products' }).click();
  await page.getByRole('button', { name: 'New product' }).click();
  await page.getByLabel('SKU').fill(sku);
  await page.getByLabel('Name').fill('E2E keyboard');
  await page.getByLabel('Unit price (IDR)').fill('150000');
  await page.getByLabel('Opening stock').fill('10');
  await page.getByRole('button', { name: 'Save' }).click();
  await page.getByLabel('Search products').fill(sku);
  const row = page.getByRole('row', { name: new RegExp(sku) });
  await expect(row.getByRole('cell').nth(3)).toHaveText('10');

  await page.getByRole('link', { name: 'Invoices' }).click();
  await page.getByRole('link', { name: 'New invoice' }).click();
  await page.locator('select[formcontrolname="customerId"]').selectOption({ index: 1 });
  const product = page.getByLabel('Product');
  await product.selectOption({ label: (await product.locator('option', { hasText: sku }).textContent())!.trim() });
  await page.getByLabel('Quantity').fill('3');
  await page.getByRole('button', { name: 'Save draft' }).click();

  await page.getByRole('button', { name: 'Issue invoice' }).click();
  await expect(page.getByRole('button', { name: 'Mark as paid' })).toBeVisible();
  const number = (await page.getByText(/INV-\d{4}-\d{4}/).first().textContent())!.match(/INV-\d{4}-\d{4}/)![0];

  const [download] = await Promise.all([
    page.waitForEvent('download'),
    page.getByRole('button', { name: 'Download PDF' }).click(),
  ]);
  expect(download.suggestedFilename()).toBe(`${number}.pdf`);
  expect(readFileSync((await download.path())!).subarray(0, 5).toString()).toBe('%PDF-');

  await page.getByRole('link', { name: 'Products' }).click();
  await page.getByLabel('Search products').fill(sku);
  await expect(page.getByRole('row', { name: new RegExp(sku) }).getByRole('cell').nth(3)).toHaveText('7');
});
