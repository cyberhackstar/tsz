import { test, expect, Page } from '@playwright/test';

const owner = '9000000000',
  trainer = '9000000010',
  member = '9000000001';
async function signIn(page: Page, phone: string) {
  await page.goto('/login');
  await page.getByLabel('Mobile number').fill(phone);
  await page.locator('input[name="password"]').fill('demo1234');
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByText('Club notices')).toBeVisible();
}

test('Home fits common screens and submits a visit through to enrolment', async ({ page }) => {
  await page.goto('/');
  await expect(page.getByText('Membership from')).toBeVisible();
  await expect(page.getByRole('link', { name: 'Chat on WhatsApp' })).toHaveAttribute(
    'href',
    'https://wa.me/qr/A3W4CF36PFYUI1?s=p',
  );
  await expect(page.locator('#visit a[href^="tel:"]')).toHaveCount(2);
  for (const width of [320, 390, 768, 1024, 1440]) {
    await page.setViewportSize({ width, height: 844 });
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(
      width,
    );
  }
  await page.getByRole('button', { name: /Mind & body/ }).click();
  await page.getByRole('button', { name: /Ask about Mind/ }).click();
  await expect(page.locator('[name="goal"]')).toHaveValue('Mind & body');
  await page.getByLabel('Your name').fill('Demo Visitor');
  await page.getByLabel('Mobile number').fill('9888812345');
  await page.getByRole('button', { name: 'Request a visit' }).click();
  await expect(page.getByText('Visit requested')).toBeVisible();
  await signIn(page, owner);
  await page.getByRole('link', { name: 'Enquiries', exact: true }).click();
  const card = page.locator('article').filter({ hasText: 'Demo Visitor' }).first();
  await card.getByLabel('Stage').selectOption('CONTACTED');
  await card.getByLabel('Desk notes').fill('Evening tour');
  await card.getByText('Save changes').click();
  await expect(page.getByText('Follow-up saved.')).toBeVisible();
  await page.reload();
  await expect(card.getByLabel('Desk notes')).toHaveValue('Evening tour');
  await card.getByText('Enrol as member').click();
  await card.getByText('Create member').click();
  await page.getByText('Open member & record payment').click();
  await expect(page.getByText('Membership not active')).toBeVisible();
  await page.getByRole('button', { name: 'payments', exact: true }).click();
  page.once('dialog', (d) => d.accept());
  await page.getByRole('button', { name: 'Record payment' }).click();
  await expect(page.getByText('Print or save PDF')).toBeVisible();
  await expect(page.getByText(/Active until/)).toBeVisible();
});

test('Mobile member books and cancels, logs a lift and shares a journal entry', async ({
  page,
}) => {
  await page.setViewportSize({ width: 390, height: 844 });
  await signIn(page, member);
  await page.getByRole('link', { name: 'Classes', exact: true }).click();
  await page.getByText('Book spot').first().click();
  await expect(page.getByText('Your place is confirmed')).toBeVisible();
  await page.reload();
  await page.getByText('Cancel booking').first().click();
  await expect(page.getByText('Your place is confirmed')).toHaveCount(0);
  await page.getByRole('link', { name: 'Workout', exact: true }).click();
  await page.getByLabel('Exercise').fill('Incline press');
  await page.getByLabel('Sets').fill('3');
  await page.getByLabel('Reps').fill('8');
  await page.getByLabel('Weight (kg)').fill('32');
  await page.getByText('Save lift').click();
  await expect(page.getByText('32 kg')).toBeVisible();
  await page.getByText('Rest 90s').first().click();
  await page.getByText('End rest').click();
  await page.getByRole('button', { name: 'More' }).click();
  await page.getByRole('link', { name: 'Coaching', exact: true }).click();
  await page.getByLabel('Message').fill('Ready for the next session');
  await page.getByText('Post update').click();
  await expect(page.getByText('Ready for the next session')).toBeVisible();
  await signIn(page, trainer);
  await page.getByRole('link', { name: 'Members', exact: true }).click();
  await page.getByText('Aarav Sharma').click();
  await page.getByRole('button', { name: 'journal' }).click();
  await expect(page.getByText('Ready for the next session')).toBeVisible();
  await expect(page.getByRole('button', { name: 'payments' })).toHaveCount(0);
});

test('A member generates a QR pass and a trainer scans its actual image', async ({
  page,
  browser,
}) => {
  await signIn(page, member);
  await page.getByRole('link', { name: 'My gym pass' }).click();
  await page.getByText('Generate QR pass').click();
  const qr = page.getByRole('img', { name: 'Single-use entry pass' });
  await expect(qr).toBeVisible();
  const bytes = Buffer.from((await qr.getAttribute('src'))!.split(',')[1], 'base64');
  const desk = await browser.newPage({ baseURL: 'http://127.0.0.1:4300' });
  await signIn(desk, trainer);
  await desk.getByRole('main').getByRole('link', { name: 'Scan pass' }).click();
  await desk
    .locator('input[type=file]')
    .setInputFiles({ buffer: bytes, name: 'entry.png', mimeType: 'image/png' });
  await expect(desk.getByText(/Aarav Sharma checked in/)).toBeVisible();
  await expect(page.getByText(/Checked in today/)).toBeVisible();
  await desk.close();
});

test('Owner pricing flows to the public site and can be retired', async ({ page }) => {
  await signIn(page, owner);
  await page.getByRole('link', { name: 'Pricing' }).click();
  await page.getByLabel('Name').fill('Quarterly trial');
  await page.getByLabel('Months').fill('3');
  await page.getByLabel('Price').fill('3500');
  await page.getByText('Add membership').click();
  await expect(page.getByText('Quarterly trial')).toBeVisible();
  await page.goto('/');
  await expect(page.getByRole('button', { name: /Quarterly trial/ })).toBeVisible();
  await page.goto('/app/memberships');
  await page.locator('li').filter({ hasText: 'Quarterly trial' }).getByText('Stop selling').click();
  await expect(page.getByText('Sell again')).toBeVisible();
  await page.goto('/');
  await expect(page.getByText('Membership from')).toBeVisible();
  await expect(page.getByRole('button', { name: /Quarterly trial/ })).toHaveCount(0);
});
