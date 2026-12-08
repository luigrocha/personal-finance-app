import { Page, expect, test } from '@playwright/test';

// Demo personas ("Ver la demo como…"): the same synthetic data seen by members with other permissions (ADR 0011).

/** Names of the navigation links (desktop side nav, or the "Más" drawer on mobile). */
async function navLabels(page: Page, isMobile: boolean): Promise<string[]> {
  if (isMobile) {
    await page.getByTestId('nav-more').click();
    const menu = page.getByRole('dialog', { name: 'Menú' });
    await expect(menu).toBeVisible();
    const labels = await menu.locator('.side-nav a .label').allTextContents();
    await page.keyboard.press('Escape');
    await expect(menu).toBeHidden();
    return labels.map((l) => l.trim());
  }
  return (await page.locator('aside .side-nav a .label').allTextContents()).map((l) => l.trim());
}

async function viewAs(page: Page, persona: 'owner' | 'editor' | 'viewer'): Promise<void> {
  await page.getByTestId('user-menu').click();
  await page.getByTestId(`persona-${persona}`).click();
}

/** Movimientos of every month (the page starts on the current month). */
async function allTransactions(page: Page): Promise<void> {
  await page.goto('/transactions');
  await expect(page.getByRole('heading', { name: 'Movimientos' })).toBeVisible();
  await clearFrom(page);
}

/** Clears "Desde"; on phones the filters fold behind the "Filtros" button first. */
async function clearFrom(page: Page): Promise<void> {
  const toggle = page.getByTestId('filters-toggle');
  if (await toggle.isVisible()) await toggle.click();
  await page.getByLabel('Desde').fill('');
}

test('login: the demo explains what to try and enters as a persona', async ({ page }) => {
  await page.goto('/login');
  const tour = page.getByTestId('demo-tour');
  await expect(tour.getByRole('heading', { name: 'Qué probar' })).toBeVisible();
  await expect(tour.getByRole('listitem')).toHaveCount(4);
  await expect(page.getByRole('group', { name: 'Entrar a la demo como…' })).toBeVisible();

  await page.getByTestId('enter-as-viewer').click();
  await expect(page.getByRole('heading', { name: 'Resumen' })).toBeVisible();
  await expect(page.getByTestId('persona-banner')).toHaveText('Viendo como Bruno Ejemplo (Lector)');
});

test('personas: Bruno (Lector) reads but can mark payments; Ana (Editor) only sees her account; back to Propietario', async ({ page, isMobile }) => {
  await page.goto('/');
  await expect(page.getByRole('heading', { name: 'Resumen' })).toBeVisible();
  expect(await navLabels(page, isMobile)).toEqual(expect.arrayContaining(['Importar', 'Miembros']));
  await expect(page.getByTestId('persona-banner')).toHaveCount(0);

  // --- Bruno: VIEWER with PAYMENTS = EDIT, only a member of the shared space
  await viewAs(page, 'viewer');
  await expect(page.getByTestId('persona-banner')).toHaveText('Viendo como Bruno Ejemplo (Lector)');
  await expect(page.getByTestId('persona-reset')).toBeVisible();
  await expect(page.getByTestId('space-switcher')).toHaveCount(0); // one space only: Casa (compartido)
  await expect.poll(() => navLabels(page, isMobile)).not.toContain('Importar');
  const brunoNav = await navLabels(page, isMobile);
  expect(brunoNav).toContain('Pagos');
  expect(brunoNav).not.toContain('Miembros');

  await allTransactions(page);
  await expect(page.getByTestId('category-readonly').first()).toBeVisible();
  await expect(page.locator('mat-select.category-select')).toHaveCount(0);

  await page.goto('/payments');
  await expect(page.getByTestId('persona-banner')).toHaveText('Viendo como Bruno Ejemplo (Lector)'); // survives navigation
  const pending = page.getByTestId('payment-row').filter({ has: page.getByTestId('mark-paid') }).first();
  await expect(pending).toBeVisible();
  const name = (await pending.locator('.name').textContent())?.trim() ?? '';
  await pending.getByTestId('mark-paid').click();
  await page.getByTestId('pay-submit').click();
  await expect(page.getByTestId('payment-row').filter({ hasText: name }).first().getByTestId('status-chip')).toContainText(/Pagado|Recibido/);

  // --- Ana: EDITOR who only sees the joint account
  await viewAs(page, 'editor');
  await expect(page.getByTestId('persona-banner')).toHaveText('Viendo como Ana Ejemplo (Editor)');
  await allTransactions(page);
  await expect(page.getByText('INTERNET CASA DEMO').first()).toBeVisible(); // joint account
  await expect(page.getByText('STREAMING CASA DEMO')).toHaveCount(0); // household card: hidden from Ana
  await expect(page.locator('mat-select.category-select').first()).toBeVisible(); // she may edit
  await expect.poll(() => navLabels(page, isMobile)).not.toContain('Miembros');
  expect(await navLabels(page, isMobile)).toContain('Importar');

  // The persona lasts for the tab
  await page.reload();
  await expect(page.getByTestId('persona-banner')).toHaveText('Viendo como Ana Ejemplo (Editor)');
  await clearFrom(page);
  await expect(page.getByText('INTERNET CASA DEMO').first()).toBeVisible();

  // --- Back to the owner: every space, section and account
  await page.getByTestId('persona-reset').click();
  await expect(page.getByTestId('persona-banner')).toHaveCount(0);
  await expect(page.getByTestId('space-switcher')).toHaveValue('2');
  await expect(page.getByText('STREAMING CASA DEMO').first()).toBeVisible();
  await expect.poll(() => navLabels(page, isMobile)).toEqual(expect.arrayContaining(['Importar', 'Miembros']));
});
