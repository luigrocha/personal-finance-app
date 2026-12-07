import { expect, test } from '@playwright/test';

test('invitations: invite someone as Lector to the shared space, see the link and the pending invitation, revoke it', async ({ page }) => {
  await page.goto('/miembros');
  await page.getByTestId('space-switcher').selectOption({ label: 'Casa (compartido)' });
  await expect(page.getByTestId('pending-invitation').filter({ hasText: 'carla@example.com' })).toBeVisible();
  await expect(page.getByTestId('audit-event').first()).toContainText('Invitó a c***@example.com como Lector');

  await page.getByTestId('invite-button').click();
  await page.getByTestId('invite-email').fill('eva.ejemplo@example.com');
  await expect(page.getByTestId('invite-role')).toHaveValue('VIEWER');
  await page.getByTestId('invite-send').click();
  await expect(page.getByTestId('invite-link')).toHaveValue(/\/invitacion\/demo-/);
  await expect(page.getByTestId('invite-expiry')).toContainText('Expira el');
  await page.getByTestId('invite-done').click();

  const eva = page.getByTestId('pending-invitation').filter({ hasText: 'eva.ejemplo@example.com' });
  await expect(eva).toContainText('Lector');
  await expect(page.getByTestId('audit-event').first()).toContainText('Invitó a e***@example.com como Lector');

  await eva.getByRole('button', { name: 'Revocar' }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Revocar' }).click();
  await expect(page.getByText('Invitación revocada')).toBeVisible();
  await expect(eva).toHaveCount(0);
  await expect(page.getByTestId('recent-invitation').filter({ hasText: 'eva.ejemplo@example.com' })).toContainText('Revocada');
});

test('invitations: the demo link shows who invites to which space', async ({ page }) => {
  await page.goto('/invitacion/demo-token');
  await expect(page.getByTestId('invitation-headline')).toHaveText('Demo User te invita a «Casa (compartido)» como Lector');
  // the token leaves the address bar (and the history entry) at once (security review 2, N6)
  await expect(page).toHaveURL(/\/invitacion$/);
  expect(await page.evaluate(() => location.href)).not.toContain('demo-token');
  await expect(page.getByTestId('invitation-accept')).toBeVisible();
  await expect(page.getByTestId('invitation-decline')).toBeVisible();

  await page.goto('/invitacion/demo-expired');
  await expect(page.getByTestId('invitation-expired')).toContainText('Esta invitación expiró');
  await expect(page).toHaveURL(/\/invitacion$/);
});
