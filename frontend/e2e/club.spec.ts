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
  await page.getByRole('button', { name: 'Yoga', exact: true }).click();
  await page.getByRole('button', { name: /Ask about Yoga/ }).click();
  await expect(page.locator('[name="goal"]')).toHaveValue('Yoga');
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

test('Owner publishes a second branch, captures a campaign lead and schedules the next call', async ({
  page,
}) => {
  await signIn(page, owner);
  await page.goto('/app/control');
  await page.getByText('Add branch').click();
  await page.getByLabel('Branch name').fill('North studio');
  await page.getByLabel('Public address').fill('Sample location, Jaipur');
  await page.getByLabel('Public mobile').fill('9666666666');
  page.once('dialog', (dialog) => dialog.accept());
  await page.getByText('Publish branch').click();
  await expect(page.getByText('North studio', { exact: true })).toBeVisible();
  await page.goto('/?utm_source=club-launch');
  await page.locator('#visit select').first().selectOption({ label: 'North studio' });
  await expect(page.getByText('Sample location, Jaipur')).toBeVisible();
  await page.getByLabel('Your name').fill('New campaign visitor');
  await page.getByLabel('Mobile number').fill('9898812345');
  await page.getByRole('button', { name: 'Request a visit' }).click();
  await expect(page.getByText('Visit requested')).toBeVisible();
  await page.goto('/app/business');
  await page.getByLabel('Branch', { exact: true }).selectOption({ label: 'North studio' });
  await expect(page.getByText('club-launch', { exact: true })).toBeVisible();
  await page.getByLabel('Assumed renewal rate').fill('85');
  await expect(page.getByText('85%', { exact: true })).toBeVisible();
  await page.getByText('Open queue', { exact: false }).click();
  const row = page.locator('li').filter({ hasText: 'New campaign visitor' });
  await row.getByText('Log contact').click();
  await row.getByLabel('Private note').fill('Visit requested');
  await row.getByText('Save outcome').click();
  await expect(row).toHaveCount(0);
  await page.getByRole('button', { name: /Scheduled/ }).click();
  await expect(row.getByText(/Last contact/)).toContainText('Visit requested');
  await page.goto('/app/control');
  await expect(page.getByText(/POST business\/contacts/).first()).toBeVisible();
});

test('Member preferences persist and trainer reviews a matched draft before publishing', async ({
  page,
}) => {
  await page.setViewportSize({ width: 375, height: 820 });
  await signIn(page, member);
  await page
    .locator('main')
    .getByRole('link', { name: /My rhythm/ })
    .click();
  await page.getByRole('button', { name: '2', exact: true }).click();
  await page.getByLabel(/Send a WhatsApp/).check();
  await page.getByText('Save preferences').click();
  await expect(page.getByText(/permissions saved/)).toBeVisible();
  await page.reload();
  await expect(page.getByLabel(/Send a WhatsApp/)).toBeChecked();
  await expect(page.getByRole('button', { name: '2', exact: true })).toHaveAttribute(
    'aria-pressed',
    'true',
  );
  await signIn(page, trainer);
  await page.getByRole('link', { name: 'Members', exact: true }).click();
  await page.getByText('Aarav Sharma').click();
  await page.getByRole('button', { name: 'workout' }).click();
  await page.getByText('Try AI match').click();
  await expect(page.getByText(/Local match/).first()).toBeVisible();
  await expect(page.locator('input[name=title]')).toHaveValue('Two day circuit');
  await page.getByText('Discard changes').click();
  await expect(page.getByText('Strength, three days')).toBeVisible();
});

test('Closed payroll creates a trainer statement and stays posted after refresh', async ({
  page,
}) => {
  await signIn(page, owner);
  await page.goto('/app/payroll');
  await page.getByLabel('Base pay').fill('18000');
  await page.getByLabel('Commission (%)', { exact: true }).fill('5');
  page.once('dialog', (dialog) => dialog.accept());
  await page.getByText('Record paid').click();
  await expect(page.getByText(/Expense #/)).toBeVisible();
  await page.reload();
  await expect(page.getByText(/Expense #/)).toBeVisible();
  await signIn(page, trainer);
  await page.goto('/app/payroll');
  await expect(page.getByText(/Base ₹18,000/)).toBeVisible();
});

test('Personal training credits move from an owner receipt to a booking and back on cancellation', async ({
  page,
}) => {
  await signIn(page, owner);
  await page.getByRole('link', { name: 'Personal training', exact: true }).click();
  const pick = page.locator('select[name=member]');
  await expect(pick.locator('option').filter({ hasText: 'Aarav Sharma' })).toHaveCount(1);
  await pick.selectOption({
    label: (await pick.locator('option').filter({ hasText: 'Aarav Sharma' }).innerText()).trim(),
  });
  await page.getByLabel('Received (₹)').fill('6500');
  page.once('dialog', (d) => d.accept());
  await page.getByText('Record pack').click();
  await expect(page.getByText(/8 of 8 remaining/)).toBeVisible();
  await signIn(page, member);
  await page.setViewportSize({ width: 390, height: 844 });
  await page.goto('/app/training');
  page.once('dialog', (d) => d.accept());
  await page.getByText('Reserve · 1 credit').first().click();
  await expect(page.getByText(/7 of 8 remaining/)).toBeVisible();
  await page.reload();
  page.once('dialog', (d) => d.accept());
  await page.getByText('Cancel session').first().click();
  await expect(page.getByText(/8 of 8 remaining/)).toBeVisible();
  await page.goto('/app/me/payments');
  const receipt = page
    .locator('tr')
    .filter({ hasText: 'Personal training' })
    .getByText('View receipt');
  await receipt.click();
  await expect(page.getByText(/Session pack · Personal training/)).toBeVisible();
});

test('Offline navigation shows a reconnect screen and caches no member records', async ({
  page,
  context,
}) => {
  await signIn(page, member);
  await page.evaluate(async () => {
    await navigator.serviceWorker.ready;
  });
  await page.reload();
  await expect(page.getByText('Training rhythm')).toBeVisible();
  const cached = await page.evaluate(async () => {
    const cache = await caches.open('tsz-connection-v2');
    return (await cache.keys()).map((req) => new URL(req.url).pathname);
  });
  expect(cached.sort()).toEqual(['/connection.html', '/tsz.svg']);
  await context.setOffline(true);
  try {
    await page.goto('/app/gate');
    await expect(page.getByText('You’re offline.')).toBeVisible();
    await expect
      .poll(() => page.locator('img').evaluate((i) => (i as HTMLImageElement).naturalWidth))
      .toBeGreaterThan(0);
  } finally {
    await context.setOffline(false);
  }
});

test('A member requests a pause on mobile and the owner approves and cancels it', async ({
  page,
}) => {
  await page.setViewportSize({ width: 360, height: 800 });
  await signIn(page, member);
  await page.locator('main').getByRole('link', { name: 'My benefits' }).click();
  const first = page.getByLabel('First day away');
  const date = (n: number) =>
    new Date(Date.now() + n * 86400000).toLocaleDateString('en-CA', { timeZone: 'Asia/Kolkata' });
  await first.fill(date(3));
  await page.getByLabel('Last day away').fill(date(6));
  await expect(page.getByText(/4 days away · New expiry/)).toBeVisible();
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(360);
  await page.getByRole('button', { name: 'Request pause' }).click();
  await expect(page.getByText('Pending', { exact: true })).toBeVisible();
  await signIn(page, owner);
  await page.getByRole('link', { name: /1 pause request to review/ }).click();
  page.once('dialog', (d) => d.accept());
  await page.getByRole('button', { name: 'Approve · +4d' }).click();
  await expect(page.getByText('Scheduled', { exact: true })).toBeVisible();
  await page.reload();
  page.once('dialog', (d) => d.accept());
  await page.getByRole('button', { name: 'Cancel pause' }).click();
  await expect(page.getByText('No open requests.')).toBeVisible();
  await page.getByRole('button', { name: 'History' }).click();
  await expect(page.getByText('Resumed', { exact: true })).toBeVisible();
  await signIn(page, trainer);
  await page.goto('/app/benefits');
  await expect(page).toHaveURL(/app\/home/);
});

test('An invitation becomes an enquiry, paid referral and one owner-approved reward', async ({
  page,
}) => {
  await page.setViewportSize({ width: 360, height: 810 });
  await signIn(page, member);
  await page.goto('/app/benefits');
  await page.getByRole('button', { name: /Create invite link/ }).click();
  await expect(page.getByAltText('Scan to request a club visit')).toBeVisible();
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(360);
  const link = await page.getByLabel('Invitation link').inputValue();
  expect(link).not.toContain(member);
  await page.goto(link);
  await expect(page.getByText(/here on a member invitation/)).toBeVisible();
  await page.getByLabel('Your name').fill('Invite Visitor');
  await page.getByLabel('Mobile number').fill('9888800112');
  await page.getByRole('button', { name: 'Request a visit' }).click();
  await expect(page.getByText('Visit requested')).toBeVisible();
  await page.setViewportSize({ width: 1280, height: 900 });
  await signIn(page, owner);
  await page.goto('/app/benefits');
  await expect(page.getByText('Aarav Sharma → Invite Visitor')).toBeVisible();
  await expect(page.getByText('Credit 7 days')).toHaveCount(0);
  await page.getByRole('link', { name: /Open enquiries/ }).click();
  const row = page.locator('article').filter({ hasText: 'Invite Visitor' }).first();
  await row.getByText('Enrol as member').click();
  await row.getByText('Create member').click();
  await page.getByText('Open member & record payment').click();
  await page.getByRole('button', { name: 'payments', exact: true }).click();
  page.once('dialog', (d) => d.accept());
  await page.getByRole('button', { name: 'Record payment' }).click();
  await expect(page.getByText('Print or save PDF')).toBeVisible();
  await page.goto('/app/home');
  await page.getByRole('link', { name: /1 referral reward to review/ }).click();
  await expect(page.locator('a.proof')).toContainText('₹1,200');
  page.once('dialog', (d) => d.accept());
  await page.getByRole('button', { name: 'Credit 7 days' }).click();
  await expect(page.getByText('Credited', { exact: true })).toBeVisible();
  await page.reload();
  await expect(page.getByText('Credited', { exact: true })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Credit 7 days' })).toHaveCount(0);
  await signIn(page, member);
  await page.goto('/app/benefits');
  await expect(
    page.locator('.numbers div').filter({ hasText: 'Days earned' }).locator('strong'),
  ).toHaveText('7');
  await expect(page.getByText(/Invite Visitor/)).toHaveCount(0);
  page.once('dialog', (d) => d.accept());
  await page.getByRole('button', { name: 'Disable link' }).click();
  await expect(page.getByRole('button', { name: /Create invite link/ })).toBeVisible();
});

test('The crest, photo controls and visit interest work at small phone widths', async ({
  page,
}) => {
  await page.setViewportSize({ width: 320, height: 640 });
  await page.goto('/');
  const brand = page.locator('.site-nav tsz-brand img');
  await expect(brand).toHaveAttribute('src', 'tsz.svg');
  await brand.evaluate(async (img) => (img as HTMLImageElement).decode());
  await page.evaluate(() => document.fonts.ready);
  expect(
    await page.locator('.hero h1').evaluate((h) => h.scrollWidth - h.clientWidth),
  ).toBeLessThanOrEqual(2);
  await expect(page.locator('.campaign.active')).toHaveAttribute('data-image', 'strength');
  await page.getByLabel('Previous photo').click();
  await expect(page.locator('.caption')).toContainText('Yoga');
  await page.getByLabel('Next photo').click();
  await expect(page.locator('.caption')).toContainText('Strength training');
  await page.getByLabel('Previous photo').click();
  await page.getByRole('link', { name: 'Book a visit' }).click();
  await expect(page.locator('[name=goal]')).toHaveValue('Mind & body');
  await page.getByLabel('Your name').fill('Gallery Guest');
  await page.getByLabel('Mobile number').fill('1234');
  await page.getByLabel('Your name').click();
  await expect(page.getByText('Enter a valid 10-digit mobile number.')).toBeVisible();
  await page.getByLabel('Mobile number').fill('9888800334');
  const received = page.waitForResponse(
    (r) => r.url().endsWith('/api/public/leads') && r.request().method() === 'POST',
  );
  await page.getByRole('button', { name: 'Request a visit' }).click();
  const response = await received;
  expect(response.ok()).toBe(true);
  expect(response.request().postDataJSON().goal).toBe('Mind & body');
  await expect(page.getByText('Visit requested')).toBeVisible();
  await signIn(page, owner);
  await page.goto('/app/leads');
  await expect(page.locator('article').filter({ hasText: 'Gallery Guest' }).first()).toContainText(
    'Mind & body',
  );
});

test('Workspace search respects coach assignments and keeps member accounts out of the directory', async ({
  page,
}) => {
  await signIn(page, trainer);
  await page.keyboard.press('Control+k');
  const search = page.getByRole('combobox', { name: 'Search in your workspace' });
  await search.fill('Aarav');
  await expect(page.getByRole('option', { name: /Aarav Sharma/ })).toBeVisible();
  await search.fill('Neha Gupta');
  await expect(page.getByText('No matching results.')).toBeVisible();
  await search.fill('business');
  await expect(page.getByRole('option', { name: /Business insights/ })).toHaveCount(0);
  await search.fill('Aarav');
  await search.press('Enter');
  await expect(page.getByRole('heading', { name: 'Aarav Sharma' })).toBeVisible();
  await page.setViewportSize({ width: 360, height: 780 });
  await signIn(page, member);
  const directory: string[] = [];
  page.on('request', (r) => {
    if (new URL(r.url()).pathname === '/api/members') directory.push(r.url());
  });
  await page.getByRole('button', { name: 'Search workspace' }).click();
  await search.fill('Aarav');
  await expect(page.getByText('No matching results.')).toBeVisible();
  await search.fill('benefits');
  await search.press('Enter');
  await expect(page.getByText('Pause membership', { exact: true })).toBeVisible();
  expect(directory).toEqual([]);
});

test('The owner can inspect a chart and jump straight to a member by phone', async ({ page }) => {
  await signIn(page, owner);
  const chart = page.getByRole('group', { name: 'Income and expenses by month' });
  const point = chart.getByRole('button').first();
  const exact = await point.getAttribute('aria-label');
  await point.click();
  await expect(chart.locator('..').getByText(exact!, { exact: true })).toBeVisible();
  await page.getByRole('button', { name: 'Search workspace' }).click();
  const search = page.getByRole('combobox', { name: 'Search in your workspace' });
  await search.fill('9000000004');
  await page.getByRole('option', { name: /Neha Gupta/ }).click();
  await expect(page.getByRole('heading', { name: 'Neha Gupta' })).toBeVisible();
  await page.keyboard.press('Control+k');
  await search.press('ArrowDown');
  await expect(search).toHaveAttribute('aria-activedescendant', 'result-1');
  await search.fill('no matches');
  await expect(page.getByText('No matching results.')).toBeVisible();
  await page.keyboard.press('Escape');
  await expect(page.getByRole('dialog')).toHaveCount(0);
  await page.keyboard.press('Control+k');
  await expect(search).toHaveValue('');
});

test('Class calendar, one-date cancellation, private updates and next weekly slot', async ({
  page,
}) => {
  await signIn(page, member);
  await page.goto('/app/classes');
  const yoga = page.locator('article.class-item').filter({ hasText: 'Yoga' });
  const original = await yoga.locator('.date span').innerText();
  await yoga.getByText('Book spot').click();
  await expect(yoga.getByText('Your place is confirmed')).toBeVisible();
  const file = page.waitForEvent('download');
  await yoga.getByText('Add to calendar').click();
  const download = await file;
  const { readFile } = await import('node:fs/promises');
  const contents = await readFile(await download.path(), 'utf8');
  expect(contents).toContain('SUMMARY:Yoga · The Sweat Zone');
  expect(contents).toMatch(/DTSTART:\d{8}T003000Z\r\nDTEND:\d{8}T013000Z/);
  expect(contents).not.toContain('Aarav');
  await signIn(page, owner);
  await page.goto('/app/classes');
  await yoga.getByText('Manage').click();
  await yoga.getByLabel('Reason shown in updates').fill('Studio maintenance');
  await yoga.getByRole('button', { name: 'Cancel this date' }).click();
  await expect(yoga.locator('.date span')).not.toHaveText(original);
  await page.locator('.class-tabs').getByText('Changes').click();
  await expect(page.locator('article.record')).toContainText('Studio maintenance');
  await page.setViewportSize({ width: 360, height: 780 });
  await signIn(page, member);
  const bell = page.getByRole('button', { name: 'Club updates' });
  await bell.click();
  const inbox = page.getByRole('dialog', { name: 'Club updates' });
  await inbox.getByRole('button', { name: /Studio maintenance/ }).click();
  await expect(yoga.locator('.date span')).not.toHaveText(original);
  await expect(yoga.getByText('Book spot')).toBeVisible();
  await yoga.getByText('Book spot').click();
  await expect(yoga.getByText('Your place is confirmed')).toBeVisible();
  await yoga.getByText('Cancel booking').click();
  await expect(yoga.getByText('Book spot')).toBeVisible();
  await bell.click();
  await inbox.getByText('Mark all shown as read').click();
  await expect(inbox.getByText(/· 0 unread/)).toBeVisible();
  await page.reload();
  await bell.click();
  await expect(inbox.getByText(/· 0 unread/)).toBeVisible();
});

test('Trainer keeps an attendance register after class and the member sees only their own results', async ({
  page,
}) => {
  await signIn(page, trainer);
  await page.setViewportSize({ width: 320, height: 700 });
  await page.goto('/app/classes');
  await page.locator('.class-tabs').getByText('Attendance').click();
  const yoga = page.locator('article.record').filter({ hasText: 'Yoga' });
  const row = yoga.locator('.participant').filter({ hasText: 'Aarav Sharma' });
  await row.getByText('Absent').click();
  await expect(row.getByText('Absent')).toHaveAttribute('aria-pressed', 'true');
  await page.reload();
  await page.locator('.class-tabs').getByText('Attendance').click();
  await expect(row.getByText('Absent')).toHaveAttribute('aria-pressed', 'true');
  expect(await page.evaluate(() => document.body.scrollWidth)).toBeLessThanOrEqual(320);
  await signIn(page, member);
  await page.goto('/app/classes');
  await page.getByText('My history').click();
  await expect(yoga.getByText('Absent')).toBeVisible();
  await expect(page.getByText('Priya Meena')).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Present', exact: true })).toHaveCount(0);
});

test('Every activity has a single portrait and a visit enquiry for its own discipline', async ({
  page,
}) => {
  const photos = new Set<string>();
  page.on('response', (r) => {
    const path = new URL(r.url()).pathname;
    if (path.startsWith('/images/club-') && r.ok()) photos.add(path);
  });
  await page.setViewportSize({ width: 353, height: 768 });
  await page.goto('/');
  const cards = page.locator('#programs .program-card');
  await expect(cards).toHaveCount(8);
  await expect(page.locator('#programs img[src*="flyer"]')).toHaveCount(0);
  const names = [
    'Weight training',
    'Group sessions',
    'Yoga',
    'Zumba & aerobics',
    'HIIT',
    'Core workout',
    'Body flexibility',
    'Open area',
  ];
  for (const [i, name] of names.entries()) {
    const card = cards.nth(i);
    await expect(card).toHaveAccessibleName(name);
    await card.click();
    const sheet = page.getByRole('dialog', { name, exact: true });
    await expect(sheet.getByRole('heading')).toHaveText(name);
    await expect(sheet.locator('p')).toBeVisible();
    if (i === 0) {
      await page.keyboard.press('Escape');
      await expect(card).toBeFocused();
      await card.press('Enter');
    }
    await sheet.getByRole('button', { name: 'Ask about ' + name }).click();
    await expect(page.locator('select[name=goal]')).toHaveValue(name);
    await expect(sheet).toHaveCount(0);
  }
  expect([...photos].sort()).toEqual(['/images/club-movement.webp', '/images/club-training.webp']);
  for (const width of [320, 353, 390, 768, 990, 1440]) {
    await page.setViewportSize({ width, height: 860 });
    expect(
      await cards.evaluateAll((els) =>
        els.every(
          (el) => el.scrollWidth <= el.clientWidth + 1 && el.scrollHeight <= el.clientHeight + 1,
        ),
      ),
    ).toBe(true);
  }
});

test('A guided workout resumes across reloads and reaches the coach and owner for one review', async ({
  page,
}) => {
  test.setTimeout(90000);
  await page.setViewportSize({ width: 353, height: 740 });
  await signIn(page, member);
  await page.locator('main').getByRole('link', { name: 'Workout studio' }).click();
  await page.getByLabel('Training plan').selectOption({ label: 'Strength, three days' });
  await page.getByLabel('Plan day').selectOption('Monday');
  await page.getByRole('button', { name: 'Start workout' }).click();
  await expect(page.locator('.exercise')).toHaveText('Bench press');
  await page.getByLabel('Repetitions').fill('8');
  await page.getByLabel('Load (kg)').fill('52.5');
  await page.getByRole('button', { name: 'Log set' }).click();
  await expect(page.getByText('1 of 7 sets', { exact: true })).toBeVisible();
  await expect(page.getByRole('button', { name: /Rest .*Skip/ })).toBeVisible();
  await page.reload();
  await expect(page.getByText('1 of 7 sets', { exact: true })).toBeVisible();
  await expect(page.getByLabel('Load (kg)')).toHaveValue('52.5');
  await page.getByRole('button', { name: 'Log set' }).click();
  await expect(page.getByText('2 of 7 sets', { exact: true })).toBeVisible();
  await page.getByRole('button', { name: 'Undo last set' }).click();
  await expect(page.getByText('1 of 7 sets', { exact: true })).toBeVisible();
  await page.getByRole('button', { name: /Rope pushdown/ }).click();
  await page.getByRole('button', { name: 'Time', exact: true }).click();
  await page.getByLabel('Seconds').fill('25');
  await page.getByRole('button', { name: 'Log set' }).click();
  await expect(page.getByText('2 of 7 sets', { exact: true })).toBeVisible();
  expect(await page.evaluate(() => document.body.scrollWidth)).toBeLessThanOrEqual(353);
  await page.getByRole('button', { name: 'Finish workout' }).click();
  await page.getByLabel('Effort out of 10').selectOption({ label: '7' });
  await page.getByLabel('Note to coach').fill('Second exercise felt smoother.');
  await page.getByRole('button', { name: 'Save workout' }).click();
  await expect(page.locator('.entry').filter({ hasText: 'Awaiting review' })).toContainText(
    '420 kg',
  );
  await signIn(page, owner);
  await page.getByRole('link', { name: /1 workout awaiting feedback/ }).click();
  await page.locator('.entry').filter({ hasText: 'Aarav Sharma' }).click();
  await expect(page.getByText('Second exercise felt smoother.')).toBeVisible();
  await signIn(page, trainer);
  await page.getByRole('link', { name: /1 workout awaiting feedback/ }).click();
  await page.locator('.entry').filter({ hasText: 'Aarav Sharma' }).click();
  await expect(page.locator('.details')).toContainText('25 s · Bodyweight');
  await page.getByLabel('Feedback for Aarav Sharma').fill('Great control on the second exercise.');
  await page.getByRole('button', { name: 'Send feedback' }).click();
  await expect(page.getByText('No workouts waiting for feedback.')).toBeVisible();
  await signIn(page, member);
  await page.getByRole('button', { name: 'Club updates' }).click();
  await page.getByText('Your workout has feedback').click();
  await page.locator('.entry').first().click();
  await expect(page.getByText('Great control on the second exercise.')).toBeVisible();
  await page.reload();
  await page.locator('.entry').first().click();
  await expect(page.locator('.note')).toContainText('Coach Vikram');
  await expect(page.getByRole('button', { name: 'Send feedback' })).toHaveCount(0);
  await page.locator('main').getByRole('link', { name: 'My plan' }).click();
  await expect(page.getByText('52.5 kg', { exact: true })).toBeVisible();
});

test('Owner delegates, checks trainer history and downloads a private expiry report on mobile', async ({
  page,
}) => {
  await page.setViewportSize({ width: 390, height: 844 });
  await signIn(page, owner);
  await page.goto('/app/trainers');
  for (const name of [/Edit dates/, /Offline payments/]) {
    const grant = page.getByRole('switch', { name }).first();
    await expect(grant).toHaveAttribute('aria-checked', 'false');
    const box = await grant.boundingBox();
    expect(box!.x + box!.width).toBeLessThanOrEqual(390);
    page.once('dialog', (d) => d.accept());
    await grant.click();
    await expect(grant).toHaveAttribute('aria-checked', 'true');
  }
  await page.goto('/app/members');
  await page.getByRole('button', { name: 'Add member' }).click();
  await page.locator('input[name="name"]').fill('Membership Tester');
  await page.locator('input[name="phone"]').fill('9888812889');
  await page.locator('select[name="trainerId"]').selectOption({ label: 'Coach Vikram' });
  await page.locator('input[name="goal"]').fill('=SUM(4,5)');
  await page.getByLabel('Contact email').fill('example@example.test');
  await page.getByLabel('Email reminders').check();
  await page.getByLabel('Starting plans').selectOption('AUTO');
  await page.getByLabel('Food preference').selectOption('VEGAN');
  await page.getByLabel('Training experience').selectOption('NEW');
  await page.getByLabel(/The member is 18/).check();
  await page.getByRole('button', { name: 'Create account' }).click();
  await expect(page.getByText(/Membership Tester can sign in/)).toBeVisible();
  await page.evaluate(() => sessionStorage.clear());
  await signIn(page, trainer);
  await page.goto('/app/members');
  await page.getByRole('link', { name: 'Membership Tester' }).click();
  await page.getByRole('button', { name: 'Offline payment' }).click();
  await page.locator('select[name="mode"]').selectOption('Cash');
  page.once('dialog', (d) => d.accept());
  await page.getByRole('button', { name: 'Record payment' }).click();
  await expect(page.getByText('Print or save PDF')).toBeVisible();
  await expect(page.getByRole('button', { name: 'View receipt' })).toHaveCount(0);
  await page.getByRole('button', { name: 'overview', exact: true }).click();
  await page.getByRole('button', { name: 'Edit dates' }).click();
  const end = new Date(Date.now() + 5 * 864e5).toISOString().slice(0, 10);
  await page.getByLabel('Membership end').fill(end);
  await page.getByLabel('Reason for change').fill('Match register entry');
  await page.getByRole('button', { name: 'Save dates' }).click();
  await expect(page.getByText('Membership dates updated.')).toBeVisible();
  await page.getByRole('button', { name: 'diet', exact: true }).click();
  await expect(page.getByText(/Plant-based · a sample day/)).toBeVisible();
  await expect(page.getByText(/Tofu or rajma/)).toBeVisible();
  await page.evaluate(() => sessionStorage.clear());
  await signIn(page, owner);
  await page.goto('/app/renewals');
  await page.getByRole('button', { name: /Due within 7 days/ }).click();
  await expect(page.getByLabel('Expires through')).toBeHidden();
  await page.getByRole('button', { name: /Trainer, branch/ }).click();
  await page.getByLabel('Expires through').fill(end);
  await page.getByLabel('Find a member').fill('9888812889');
  await expect(page.getByRole('link', { name: 'Membership Tester' })).toBeVisible();
  await expect(page.getByRole('link', { name: 'Email draft' })).toHaveAttribute('href', /^mailto:/);
  await expect(page.getByRole('button', { name: /^Email ·/ })).toBeDisabled();
  await page.getByText('Choose CSV columns').click();
  await page.getByLabel('Goal', { exact: true }).check();
  await page.getByLabel('Mobile', { exact: true }).uncheck();
  const downloading = page.waitForEvent('download');
  await page.getByRole('button', { name: /Download CSV/ }).click();
  const file = await downloading;
  const data = (await import('node:fs/promises')).readFile;
  const csv = await data(await file.path(), 'utf8');
  expect(csv).toContain('Membership Tester');
  expect(csv).toContain("'=SUM(4,5)");
  expect(csv).not.toContain('9888812889');
  expect(csv).not.toContain('Aarav Sharma');
  await page.getByRole('button', { name: /In-app reminder/ }).click();
  await page.getByRole('button', { name: /Post reminders/ }).click();
  await expect(page.getByText(/1 posted/)).toBeVisible();
  for (const width of [320, 390, 768, 1280]) {
    await page.setViewportSize({ width, height: 844 });
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(
      width,
    );
  }
  await page.getByRole('button', { name: 'Activity', exact: true }).click();
  const item = page.locator('section.event').filter({ hasText: 'Match register entry' });
  await expect(item).toContainText('Coach Vikram');
  await expect(item).toContainText(end);
  await page.goto('/app/trainers');
  for (const name of [/Edit dates/, /Offline payments/]) {
    const grant = page.getByRole('switch', { name }).first();
    page.once('dialog', (d) => d.accept());
    await grant.click();
    await expect(grant).toHaveAttribute('aria-checked', 'false');
  }
});
