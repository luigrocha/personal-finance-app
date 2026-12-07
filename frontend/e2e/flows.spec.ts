import { expect, test } from '@playwright/test';

// All data is synthetic (mock mode). Each test starts from a fresh page, so the in-memory data resets.

test('dashboard shows the normal month, the 90-day projection and pending reviews', async ({ page }) => {
  await page.goto('/');
  await expect(page.getByRole('heading', { name: 'Resumen' })).toBeVisible();
  await expect(page.locator('app-kpi-card[data-kpi]')).toHaveCount(6);
  await expect(page.getByTestId('projection-lead')).toContainText('días');
  await expect(page.getByTestId('review-line')).toContainText('por revisar');
});

test('review inbox: confirm everything with a category and learn rules', async ({ page }) => {
  await page.goto('/revisar');
  await expect(page.getByRole('heading', { name: 'Por revisar' })).toBeVisible();
  const rows = page.locator('[data-tx]');
  await expect(rows.first()).toBeVisible();
  const before = await rows.count();
  expect(before).toBeGreaterThan(0);

  // One by one
  await rows.first().getByTestId('confirm-one').click();
  await expect(rows).toHaveCount(before - 1);

  // The rest in bulk, with a new category and a rule
  await page.getByTestId('select-all').click();
  await page.getByTestId('bulk-category').click();
  await page.getByRole('option', { name: 'Supermercado' }).click();
  await page.getByTestId('confirm-selected').click();
  await expect(page.getByTestId('review-empty')).toBeVisible();

  await page.goto('/rules');
  await expect(page.getByText('Supermercado').first()).toBeVisible();
});

test('payments: mark a pending payment as paid and undo it', async ({ page }) => {
  await page.goto('/payments');
  const pending = page.getByTestId('payment-row').filter({ has: page.getByTestId('mark-paid') }).first();
  await expect(pending).toBeVisible();
  const name = (await pending.locator('.name').textContent())?.trim() ?? '';
  await pending.getByTestId('mark-paid').click();
  await page.getByTestId('pay-submit').click();
  const row = page.getByTestId('payment-row').filter({ hasText: name }).first();
  await expect(row.getByTestId('status-chip')).toContainText(/Pagado|Recibido/);
  await row.getByTestId('undo').click();
  await page.getByRole('button', { name: /Deshacer|Confirmar|Sí/ }).last().click();
  await expect(row.getByTestId('mark-paid')).toBeVisible();
});

test('goals: create a dated goal and register a contribution', async ({ page }) => {
  await page.goto('/metas');
  await expect(page.locator('[data-goal]')).toHaveCount(3);
  await page.getByTestId('add-goal').click();
  await page.getByTestId('goal-name').fill('Auto E2E');
  await page.getByTestId('goal-target').fill('10000');
  await page.getByTestId('goal-date').fill('2027-12-01');
  await page.getByTestId('goal-save').click();
  const card = page.locator('[data-goal]').filter({ hasText: 'Auto E2E' });
  await expect(card).toBeVisible();
  await expect(card.getByTestId('goal-status')).toContainText('/mes hasta');

  await card.getByTestId('contribute').click();
  await page.getByTestId('contribution-amount').fill('2500');
  await page.getByTestId('contribution-save').click();
  await expect(card.getByTestId('goal-saved')).toContainText('2.500');
  await expect(card.getByRole('progressbar')).toHaveAttribute('aria-valuenow', '25');
});

test('recurring charges: shows the monthly total, a price increase and a cancelled subscription', async ({ page }) => {
  await page.goto('/recurrentes');
  await expect(page.getByTestId('rec-lead')).toContainText('al mes');
  await expect(page.locator('[data-rec="STREAMING FICTICIO"]').getByTestId('badge-up')).toContainText('Subió');
  await expect(page.locator('[data-rec="NUVEM DEMO"]').getByTestId('badge-missing')).toBeVisible();
});

test('recurring charges: decide to cancel and see the planned savings', async ({ page }) => {
  await page.goto('/recurrentes');
  const row = page.locator('[data-rec="ACADEMIA EXEMPLO"]');
  await row.getByTestId('decide').click();
  await page.getByTestId('decide-cancel').click();
  await expect(page.getByTestId('rec-plan')).toContainText('ahorras');
  await expect(row.getByTestId('decide')).toContainText('Cancelar');
});

test('trips: log an expense and see the trip update', async ({ page }) => {
  await page.goto('/viajes');
  await expect(page.getByTestId('trip-summary')).toBeVisible();
  await expect(page.locator('[data-line="Regalos"]').getByTestId('over-pace')).toBeVisible();
  await expect(page.locator('[data-expense]')).toHaveCount(4); // invented demo expenses
  await page.getByTestId('expense-line').click();
  await page.getByRole('option', { name: 'Transporte' }).click();
  await page.getByTestId('expense-amount').fill('20');
  await page.getByTestId('expense-description').fill('Taxi E2E');
  await page.getByTestId('expense-save').click();
  await expect(page.locator('[data-expense]')).toHaveCount(5);
  await expect(page.locator('[data-expense]').first()).toContainText('Taxi E2E');
});

test('keyboard shortcuts and the review badge', async ({ page, isMobile }) => {
  test.skip(isMobile, 'keyboard shortcuts are for desktop');
  await page.goto('/');
  await expect(page.locator('aside').getByTestId('nav-review-badge')).toBeVisible();
  await page.keyboard.press('g');
  await page.keyboard.press('r');
  await expect(page).toHaveURL(/\/revisar$/);
  await page.keyboard.press('?');
  await expect(page.getByRole('heading', { name: 'Atajos de teclado' })).toBeVisible();
});

test('mobile: "Más" opens the full menu', async ({ page, isMobile }) => {
  test.skip(!isMobile, 'bottom bar is mobile only');
  await page.goto('/');
  await page.getByTestId('nav-more').click();
  const menu = page.getByRole('dialog', { name: 'Menú' });
  await expect(menu).toBeVisible();
  await page.keyboard.press('Escape');
  await expect(menu).toBeHidden();
  await page.getByTestId('nav-more').click();
  await page.getByRole('link', { name: 'Viajes' }).click();
  await expect(menu).toBeHidden();
  await expect(page).toHaveURL(/\/viajes$/);
});

test('demo account menu: no real login, "Salir" shows the demo note and "Entrar a la demo" comes back', async ({ page }) => {
  await page.goto('/metas');
  await expect(page.getByRole('heading', { name: 'Metas de ahorro' })).toBeVisible();
  await page.getByTestId('user-menu').click(); // loads the menu chunk and opens it
  await expect(page.getByTestId('user-menu-who')).toContainText('Demo User');
  await expect(page.getByTestId('user-menu-who')).toContainText('demo@example.com');
  await page.getByTestId('logout').click();

  await expect(page).toHaveURL(/\/login$/);
  await expect(page.getByTestId('demo-note')).toHaveText('Demo: datos de ejemplo, sin login real');
  await expect(page.getByTestId('login-google')).toHaveCount(0);
  await page.getByTestId('enter-demo').click();
  await expect(page.getByRole('heading', { name: 'Resumen' })).toBeVisible();
  await expect(page.getByTestId('user-menu')).toBeVisible();
});

test('spaces: switch to the shared space and see its own data, remembered after a reload', async ({ page }) => {
  await page.goto('/patrimonio');
  const rows = page.getByTestId('asset-row');
  await expect(rows.filter({ hasText: 'Reserva de emergencia (CDB Demo)' })).toBeVisible();
  const switcher = page.getByTestId('space-switcher');
  await expect(switcher).toHaveValue('1');

  await switcher.selectOption({ label: 'Casa (compartido)' });
  await expect(rows.filter({ hasText: 'Fondo común de la casa Demo' })).toBeVisible();
  await expect(rows.filter({ hasText: 'Reserva de emergencia (CDB Demo)' })).toHaveCount(0);
  await expect(rows).toHaveCount(2);

  await page.goto('/payments');
  await expect(page.getByTestId('payment-row').filter({ hasText: 'Alquiler Casa Demo' })).toBeVisible();
  await expect(page.getByTestId('payment-row').filter({ hasText: 'Salario Demo' })).toHaveCount(0);

  await page.reload();
  await expect(page.getByTestId('space-switcher')).toHaveValue('2');
  await expect(page.getByTestId('payment-row').filter({ hasText: 'Alquiler Casa Demo' })).toBeVisible();

  await page.getByTestId('space-switcher').selectOption({ label: 'Personal' });
  await expect(page.getByTestId('payment-row').filter({ hasText: 'Salario Demo' })).toBeVisible();
});

test('members: change what a member of the shared space can do with payments', async ({ page }) => {
  await page.goto('/miembros');
  await page.getByTestId('space-switcher').selectOption({ label: 'Casa (compartido)' });
  await expect(page.getByRole('heading', { name: 'Miembros y permisos' })).toBeVisible();
  const rows = page.getByTestId('member-row');
  await expect(rows).toHaveCount(3);
  const bruno = rows.filter({ hasText: 'Bruno Ejemplo' });
  await expect(bruno.getByTestId('member-role')).toHaveText('Lector');
  await expect(rows.filter({ hasText: 'Ana Ejemplo' })).toContainText('Solo: Cuenta conjunta Demo');

  await bruno.getByRole('button', { name: 'Editar permisos' }).click();
  const payments = bruno.getByTestId('perm-PAYMENTS');
  await expect(payments).toContainText('Personalizado');
  await expect(payments.getByRole('radio', { name: 'Editar' })).toHaveAttribute('aria-checked', 'true');

  await payments.getByRole('radio', { name: 'Ver' }).click();
  await expect(payments).toContainText('Del rol');
  await bruno.getByTestId('save-member').click();
  await expect(page.getByText('Permisos de Bruno Ejemplo guardados')).toBeVisible();
  await expect(bruno.locator('app-member-editor')).toHaveCount(0);

  // saved in the (mock) backend: the editor reopens with the new level
  await bruno.getByRole('button', { name: 'Editar permisos' }).click();
  await expect(bruno.getByTestId('perm-PAYMENTS').getByRole('radio', { name: 'Ver' })).toHaveAttribute('aria-checked', 'true');
  await expect(bruno.getByTestId('perm-PAYMENTS')).toContainText('Del rol');
});
