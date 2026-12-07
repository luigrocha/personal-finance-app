// Checks the prerendered demo build (ADR 0008, "Prerendered demo"): the HTML already holds the dashboard before any
// JavaScript runs, and the app hydrates it in the browser without re-rendering it and without console errors.
//
//   npm run build:demo && npm run check:prerender
//
// 1. Static checks on dist: index.html is the prerendered dashboard (with the lead sentence), login/index.html the
//    login page, index.csr.html the client-rendered shell (the GitHub Pages 404.html fallback).
// 2. Serves dist like GitHub Pages (directory index, unknown routes → index.csr.html as 404.html) under the base
//    href of the build, and in headless Chromium (phone and desktop):
//    - `/` and `/login`: the prerendered nodes are still the ones on screen after hydration, no console error;
//    - a deep link (`/metas`), also when a fallback serves the prerendered index.html (service worker, `serve -s`):
//      the app renders that page, and the prerendered dashboard is never painted;
//    - a tab viewing the demo as another persona: the persona's data, and the owner's prerender is never painted.
//
// Env: PW_CHROME (Chrome/Chromium binary, else Playwright's), PRERENDER_PORT (default 4346).
import { existsSync, readFileSync, statSync } from 'node:fs';
import { createServer } from 'node:http';
import { extname, join, normalize } from 'node:path';
import { chromium, devices } from '@playwright/test';

const DIST = 'dist/frontend/browser';
const PORT = Number(process.env['PRERENDER_PORT'] ?? 4346);
const LEAD = 'Un mes normal hoy deja';

const problems = [];
const fail = (msg) => {
  console.error(`check:prerender FAILED: ${msg}`);
  process.exit(1);
};

// --- 1. static output ----------------------------------------------------------------------------------------
const read = (file) => (existsSync(join(DIST, file)) ? readFileSync(join(DIST, file), 'utf8') : null);
const index = read('index.html');
const login = read('login/index.html');
const csr = read('index.csr.html');
if (!index || !login || !csr)
  fail(`index.html, login/index.html and index.csr.html expected in ${DIST}: run "npm run build:demo" first`);
const leadInHtml = index.match(/data-testid="lead"[^>]*>[\s\S]*?<span[^>]*>([^<]*)<\/span>/)?.[1];
if (!leadInHtml?.includes(LEAD)) problems.push(`index.html: no prerendered lead sentence ("${LEAD} …")`);
if (!index.includes('data-prerendered="/"')) problems.push('index.html: <app-root> not marked as the prerendered "/"');
if (!index.includes('id="ng-state"')) problems.push('index.html: no transfer state');
if (!login.includes('data-prerendered="/login"') || !login.includes('data-testid="enter-demo"'))
  problems.push('login/index.html: not the prerendered login page');
if (csr.includes('data-prerendered')) problems.push('index.csr.html: should be the plain client-rendered shell');
const baseHref = index.match(/<base href="([^"]*)"/)?.[1] ?? '/';

// --- 2. serve like GitHub Pages ------------------------------------------------------------------------------
const TYPES = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'application/javascript',
  '.css': 'text/css',
  '.json': 'application/json',
  '.ico': 'image/x-icon',
  '.png': 'image/png',
  '.webmanifest': 'application/manifest+json',
};
const server = createServer((req, res) => {
  const url = new URL(req.url, 'http://x');
  let path = decodeURIComponent(url.pathname);
  if (!path.startsWith(baseHref)) {
    res.writeHead(404);
    return res.end();
  }
  path = path.slice(baseHref.length - 1);
  let file = normalize(join(DIST, path));
  if (file.startsWith(normalize(DIST)) && existsSync(file) && statSync(file).isDirectory()) {
    if (!url.pathname.endsWith('/')) {
      res.writeHead(301, { Location: `${url.pathname}/${url.search}` }); // like GitHub Pages
      return res.end();
    }
    file = join(file, 'index.html');
  }
  let status = 200;
  if (!file.startsWith(normalize(DIST)) || !existsSync(file)) {
    // GitHub Pages: 404.html (= index.csr.html). `?fallback=index` mimics a fallback to the prerendered index.html
    // (the service worker's navigation index, `serve -s`).
    if (extname(path)) {
      res.writeHead(404);
      return res.end();
    }
    status = url.searchParams.get('fallback') === 'index' ? 200 : 404;
    file = join(DIST, status === 200 ? 'index.html' : 'index.csr.html');
  }
  res.writeHead(status, { 'Content-Type': TYPES[extname(file)] ?? 'application/octet-stream' });
  res.end(readFileSync(file));
});
await new Promise((resolve) => server.listen(PORT, '127.0.0.1', resolve));
const origin = `http://localhost:${PORT}`;
const at = (route) => origin + baseHref + route.replace(/^\//, '');

/** Remembers the first element matching each selector as the parser creates it, to compare after hydration. */
function trackPrerendered(selectors) {
  window.__first = {};
  new MutationObserver((records) => {
    for (const r of records)
      for (const n of r.addedNodes) {
        if (n.nodeType !== 1) continue;
        for (const s of selectors) window.__first[s] ??= n.matches(s) ? n : (n.querySelector(s) ?? undefined);
      }
  }).observe(document, { childList: true, subtree: true });
}

const browser = await chromium.launch({
  headless: true,
  ...(process.env['PW_CHROME'] ? { executablePath: process.env['PW_CHROME'] } : {}),
});
try {
  for (const [device, options] of [
    ['phone', devices['Pixel 7']],
    ['desktop', { viewport: { width: 1280, height: 800 } }],
  ]) {
    const context = await browser.newContext({ ...options, serviceWorkers: 'block' });
    // Before any app script runs (main.js blocked): what the first paint shows.
    for (const [route, persona, painted] of [
      ['/', null, true],
      ['/login', null, true],
      ['/metas?fallback=index', null, false],
      ['/', 'viewer', false],
    ]) {
      const page = await context.newPage();
      await page.route(/\/(main|polyfills|chunk)-[^/]*\.js$/, (r) => r.abort());
      if (persona) await page.addInitScript((p) => sessionStorage.setItem('pf.persona', p), persona);
      await page.goto(at(route), { waitUntil: 'load' });
      const shown = await page.evaluate(() => {
        const root = document.querySelector('app-root');
        return !!root && root.children.length > 0 && getComputedStyle(root).display !== 'none';
      });
      const label = `${device} ${route}${persona ? ` (as ${persona})` : ''}, before JS`;
      if (shown !== painted)
        problems.push(`${label}: prerendered markup ${painted ? 'not painted' : 'painted (would flash)'}`);
      if (painted && route === '/' && !(await page.locator('[data-testid="lead"]').isVisible()))
        problems.push(`${label}: the lead sentence is not visible`);
      await page.close();
    }
    const visit = async (route, check, { persona, selectors = [] } = {}) => {
      const page = await context.newPage();
      const errors = [];
      page.on('console', (m) => {
        const text = m.text();
        // Expected: the worker is blocked here on purpose, and a GitHub Pages fallback page is answered with a 404.
        if (/Service Worker registration blocked/.test(text)) return;
        if (/status of 404/.test(text) && m.location().url.split('?')[0] === at(route).split('?')[0]) return;
        if (m.type() === 'error' || m.type() === 'warning') errors.push(`${m.type()}: ${text}`);
      });
      page.on('pageerror', (e) => errors.push(`pageerror: ${e.message}`));
      if (persona) await page.addInitScript((p) => sessionStorage.setItem('pf.persona', p), persona);
      await page.addInitScript(trackPrerendered, selectors);
      await page.goto(at(route), { waitUntil: 'networkidle' });
      await page.waitForTimeout(1500); // app stable, deferred blocks and idle work done
      const label = `${device} ${route}${persona ? ` (as ${persona})` : ''}`;
      for (const e of errors) problems.push(`${label}: ${e}`);
      await check(page, label);
      await page.close();
    };
    const sameNode = (page, selector) =>
      page.evaluate((s) => !!window.__first[s] && window.__first[s] === document.querySelector(s), selector);

    await visit(
      '/',
      async (page, label) => {
        const lead = await page.locator('[data-testid="lead"]').textContent();
        if (!lead?.includes(LEAD)) problems.push(`${label}: no lead sentence after hydration`);
        for (const s of ['[data-testid="lead"]', 'h1', 'aside', 'nav.bottom-nav'])
          if (!(await sameNode(page, s))) problems.push(`${label}: prerendered ${s} was re-rendered, not hydrated`);
      },
      { selectors: ['[data-testid="lead"]', 'h1', 'aside', 'nav.bottom-nav'] },
    );
    await visit(
      '/login',
      async (page, label) => {
        for (const s of ['h1', '[data-testid="enter-demo"]'])
          if (!(await sameNode(page, s))) problems.push(`${label}: prerendered ${s} was re-rendered, not hydrated`);
      },
      { selectors: ['h1', '[data-testid="enter-demo"]'] },
    );
    for (const route of ['/metas', '/metas?fallback=index']) {
      await visit(route, async (page, label) => {
        const h1 = (await page.locator('h1').first().textContent())?.trim();
        if (h1 !== 'Metas de ahorro') problems.push(`${label}: expected the goals page, got "${h1}"`);
        if (await page.locator('[data-testid="lead"]').count()) problems.push(`${label}: the prerendered dashboard is still there`);
      });
    }
    await visit(
      '/',
      async (page, label) => {
        const banner = (await page.getByTestId('persona-banner').textContent())?.trim();
        if (!banner?.includes('Bruno')) problems.push(`${label}: no persona banner ("${banner}")`);
        const space = await page.getByTestId('space-switcher').count();
        if (space) problems.push(`${label}: shows the owner's space switcher (prerendered data kept?)`);
      },
      { persona: 'viewer' },
    );
    await context.close();
  }
} finally {
  await browser.close();
  server.close();
}

if (problems.length) fail(`${problems.length} problem(s):\n  ${problems.join('\n  ')}`);
console.log(`check:prerender OK: "${leadInHtml.trim()}" in index.html; / and /login hydrated, deep links and personas render`);
