import { APIRequestContext, Page, expect, request } from '@playwright/test';

export const DEMO_ADMIN = { email: 'demo@example.com', password: 'demo12345' };
export const DEMO_STAFF = { email: 'staff@example.com', password: 'demo12345' };
export const PLATFORM_ADMIN = {
  email: process.env['PLATFORM_ADMIN_EMAIL'] ?? 'platform@example.com',
  password: process.env['PLATFORM_ADMIN_PASSWORD'] ?? 'platform12345',
};

const MAILHOG = process.env['E2E_MAILHOG_URL'] ?? 'http://localhost:8026';

/** A value no earlier run has used, so the tests can run again on the same database. */
export function unique(prefix: string): string {
  return `${prefix}-${Date.now().toString(36)}${Math.floor(Math.random() * 1000)}`;
}

export async function signIn(page: Page, user: { email: string; password: string }): Promise<void> {
  await page.goto('/login');
  await page.getByLabel('E-mail').fill(user.email);
  await page.getByLabel('Password').fill(user.password);
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByRole('button', { name: 'Sign out' })).toBeVisible();
}

/** Waits for the newest e-mail to the address in MailHog and returns the set-password link in it. */
export async function linkFromEmail(to: string): Promise<{ subject: string; link: string }> {
  const api: APIRequestContext = await request.newContext();
  try {
    for (let attempt = 0; attempt < 40; attempt++) {
      const response = await api.get(`${MAILHOG}/api/v2/search?kind=to&query=${encodeURIComponent(to)}`);
      const { items } = (await response.json()) as { items: { Content: { Headers: { Subject: string[] }; Body: string } }[] };
      if (items.length) {
        // Quoted-printable: lines are cut with "=" at the end, and "=" itself is "=3D".
        const body = items[0].Content.Body.replace(/=\r?\n/g, '').replace(/=3D/g, '=');
        const link = body.match(/https?:\/\/\S+\/set-password#[A-Za-z0-9_-]{43}/)?.[0];
        if (link) {
          return { subject: items[0].Content.Headers.Subject[0], link };
        }
      }
      await new Promise((resolve) => setTimeout(resolve, 250));
    }
    throw new Error(`No e-mail with a link reached ${to}`);
  } finally {
    await api.dispose();
  }
}

/** Opens an e-mailed link in this app (the link may name another host, e.g. in CI). */
export function pathOf(link: string): string {
  const url = new URL(link);
  return url.pathname + url.hash;
}
