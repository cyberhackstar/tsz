import { test, expect, Page } from '@playwright/test';

async function signIn(page: Page, phone: string) {
  await page.goto('/login');
  await page.getByLabel('Mobile number').fill(phone);
  await page.locator('input[name="password"]').fill('demo1234');
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page).toHaveURL(/\/app\/home/);
}
const fits = async (page: Page) =>
  expect(
    await page.evaluate(() => document.documentElement.scrollWidth),
    page.url(),
  ).toBeLessThanOrEqual(page.viewportSize()!.width);
async function open(page: Page, name: string, heading: string) {
  await page.getByRole('button', { name: 'More' }).click();
  await page.getByRole('link', { name, exact: true }).click();
  await expect(page.getByRole('heading', { level: 1, name: heading })).toBeVisible();
}

test('Owner uses the growth pages on a phone', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 });
  await signIn(page, '9000000000');
  await open(page, 'Forecast', 'Forecast.');
  await expect(page.getByText('Renewals coming due')).toBeVisible();
  await fits(page);
  await open(page, 'Trainer performance', 'Trainer performance.');
  await expect(page.getByRole('heading', { name: 'Coach Vikram' })).toBeVisible();
  await fits(page);
  await open(page, 'Journeys', 'Journeys.');
  await expect(page.getByRole('heading', { name: 'Birthday wishes' })).toBeVisible();
  await fits(page);
  await open(page, 'Entry devices', 'Entry devices.');
  await page.getByLabel('Device name').fill('Front door');
  await page.getByLabel('Type').selectOption('FACE');
  await page.getByLabel('Branch').selectOption({ index: 0 });
  await page.getByRole('button', { name: 'Pair device' }).click();
  await expect(page.getByText('Device key, shown once')).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Front door' })).toBeVisible();
  await fits(page);
  await open(page, 'App branding', 'App branding.');
  await page.getByLabel('Short name').fill('Sweat');
  await page.getByRole('button', { name: 'Save', exact: true }).click();
  await expect(page.getByText('Branding saved.')).toBeVisible();
  await fits(page);
});

test('Member keeps progress photos private until sharing with the coach', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 });
  await signIn(page, '9000000001');
  await open(page, 'Progress', 'Aarav Sharma');
  const png = await page.evaluate(() => {
    const canvas = document.createElement('canvas');
    canvas.width = 300;
    canvas.height = 400;
    const g = canvas.getContext('2d')!;
    g.fillStyle = '#888';
    g.fillRect(0, 0, 300, 400);
    return canvas.toDataURL('image/png').split(',')[1];
  });
  const file = { name: 'me.png', mimeType: 'image/png', buffer: Buffer.from(png, 'base64') };
  const add = page.getByLabel('Add today’s photo');
  await add.setInputFiles(file);
  await expect(page.getByRole('button', { name: 'Delete' })).toHaveCount(1);
  await add.setInputFiles(file);
  await expect(page.getByRole('heading', { name: 'Comparison report' })).toBeVisible();
  await expect(page.getByRole('img', { name: /front photo/ })).toHaveCount(2);
  await fits(page);
  await page.getByLabel('Share with my coach').check();
  await expect(page.getByText('Your coach can see your photos.')).toBeVisible();

  await signIn(page, '9000000010');
  await page.getByRole('link', { name: 'Members', exact: true }).click();
  await expect(page).toHaveURL(/\/app\/members/);
  await page.getByText('Aarav Sharma', { exact: true }).click();
  await page.getByRole('button', { name: 'progress' }).click();
  await expect(page.getByRole('img', { name: /front photo/ })).toHaveCount(2);
  await expect(page.getByRole('button', { name: 'Delete' })).toHaveCount(0);
});
