import { expect, test } from '@playwright/test';

// Phones: no page may scroll sideways. Wide tables scroll inside their card (design critique 2026-12-07, N1).
const ROUTES = ['/', '/transactions', '/revisar', '/payments', '/budgets', '/recurrentes', '/metas', '/viajes', '/import', '/patrimonio', '/rules', '/miembros'];

test('no page is wider than the phone screen', async ({ page, isMobile }) => {
  test.skip(!isMobile, 'phone layout only');
  for (const route of ROUTES) {
    await page.goto(route);
    await page.waitForLoadState('networkidle');
    await page.evaluate(() => window.scrollTo(0, document.body.scrollHeight));
    await page.waitForTimeout(300);
    const width = await page.evaluate(() => document.documentElement.scrollWidth);
    const viewport = page.viewportSize()!.width;
    expect(width, `${route} is ${width}px wide on a ${viewport}px screen`).toBeLessThanOrEqual(viewport);
  }
});
