// Checks that the Content-Security-Policy nginx sends (security-headers.inc, ADR 0012) does not break the app.
//
//   npx ng build && npm run check:csp
//
// 1. Every inline <script> of the production index.html must be allowed by a 'sha256-…' in script-src (Angular's
//    critical-CSS inliner writes one; its hash changes only if Angular changes that snippet).
// 2. Serves dist/frontend/browser like nginx does (SPA fallback + the same headers), opens a few routes in headless
//    Chromium, lets the service worker take control and reloads, and fails on any CSP violation reported by the
//    page or its workers. Without a backend the app shows the login page / API errors: that is fine here.
//
// Env: PW_CHROME (Chrome/Chromium binary, else Playwright's), CSP_PORT (default 4345), CSP_SKIP_SW=1 to skip the
// service-worker step (it waits for Angular's registerWhenStable).
import { createHash } from 'node:crypto';
import { existsSync, readFileSync, statSync } from 'node:fs';
import { createServer } from 'node:http';
import { extname, join, normalize } from 'node:path';
import { chromium } from '@playwright/test';

const DIST = 'dist/frontend/browser';
const PORT = Number(process.env['CSP_PORT'] ?? 4345);
const ROUTES = ['/', '/login', '/metas', '/revisar'];

const fail = (msg) => {
  console.error(`check:csp FAILED: ${msg}`);
  process.exit(1);
};

// --- headers from the nginx include (single source of truth) -------------------------------------------------
const headers = {};
for (const m of readFileSync('security-headers.inc', 'utf8').matchAll(
  /^add_header\s+(\S+)\s+"([^"]*)"\s+always;/gm,
)) {
  headers[m[1]] = m[2].replace('$pf_csp_upgrade', ''); // plain http here: no upgrade-insecure-requests
}
const csp = headers['Content-Security-Policy'];
if (!csp) fail('no Content-Security-Policy in security-headers.inc');
const directive = (name) =>
  (
    csp
      .split(';')
      .map((d) => d.trim().split(/\s+/))
      .find(([n]) => n === name) ?? []
  ).slice(1);

// --- 1. inline scripts vs script-src hashes ------------------------------------------------------------------
if (!existsSync(join(DIST, 'index.html')))
  fail(`${DIST}/index.html not found: run "npx ng build" first`);
const index = readFileSync(join(DIST, 'index.html'), 'utf8');
const scriptSrc = directive('script-src');
for (const m of index.matchAll(/<script(?![^>]*\bsrc=)[^>]*>([\s\S]*?)<\/script>/g)) {
  const hash = `'sha256-${createHash('sha256').update(m[1]).digest('base64')}'`;
  if (!scriptSrc.includes(hash)) {
    fail(
      `inline script not allowed by script-src; add ${hash} to security-headers.inc:\n  ${m[1].slice(0, 160)}`,
    );
  }
}
if (/\son[a-z]+=/i.test(index.replace(/<noscript>[\s\S]*?<\/noscript>/g, ''))) {
  fail('index.html has an inline event handler (on…=), which script-src blocks');
}

// --- 2. serve like nginx and load the app --------------------------------------------------------------------
const TYPES = {
  '.html': 'text/html',
  '.js': 'application/javascript',
  '.css': 'text/css',
  '.json': 'application/json',
  '.ico': 'image/x-icon',
  '.png': 'image/png',
  '.svg': 'image/svg+xml',
  '.webmanifest': 'application/manifest+json',
  '.txt': 'text/plain',
  '.woff2': 'font/woff2',
};
const server = createServer((req, res) => {
  const path = decodeURIComponent(new URL(req.url, 'http://x').pathname);
  if (path.startsWith('/api/') || path.startsWith('/oauth2/')) {
    res.writeHead(503, { ...headers, 'Content-Type': 'application/problem+json' });
    return res.end('{"status":503,"title":"No backend in check:csp"}');
  }
  let file = normalize(join(DIST, path));
  if (!file.startsWith(normalize(DIST)) || !existsSync(file) || statSync(file).isDirectory()) {
    file = extname(path) ? null : join(DIST, 'index.html'); // SPA fallback for routes only (try_files)
  }
  if (!file) {
    res.writeHead(404, headers);
    return res.end();
  }
  res.writeHead(200, {
    ...headers,
    'Content-Type': TYPES[extname(file)] ?? 'application/octet-stream',
  });
  res.end(readFileSync(file));
});
await new Promise((resolve) => server.listen(PORT, '127.0.0.1', resolve));
const base = `http://localhost:${PORT}`;

const violations = [];
const browser = await chromium.launch({
  headless: true,
  ...(process.env['PW_CHROME'] ? { executablePath: process.env['PW_CHROME'] } : {}),
});
try {
  const context = await browser.newContext({ serviceWorkers: 'allow' });
  await context.addInitScript(() => {
    document.addEventListener('securitypolicyviolation', (e) =>
      console.error(
        `[csp-violation] ${e.violatedDirective} blocked ${e.blockedURI || 'inline'} (${e.sourceFile}:${e.lineNumber})`,
      ),
    );
  });
  const onConsole = (where) => (msg) => {
    const text = msg.text();
    if (
      /csp-violation|Content Security Policy|Refused to (load|execute|apply|connect|frame)/i.test(
        text,
      )
    ) {
      violations.push(`${where}: ${text}`);
    }
  };
  context.on('console', onConsole('context'));
  const page = await context.newPage();
  page.on('console', onConsole('page'));
  page.on('pageerror', (err) => {
    if (/Content Security Policy|unsafe-eval/i.test(err.message))
      violations.push(`pageerror: ${err.message}`);
  });

  for (const route of ROUTES) {
    await page.goto(base + route, { waitUntil: 'networkidle' });
    const rendered = await page.evaluate(
      () => document.querySelector('app-root')?.children.length ?? 0,
    );
    if (!rendered) violations.push(`${route}: <app-root> stayed empty (bootstrap blocked?)`);
    const styled = await page.evaluate(() =>
      [...document.styleSheets].some(
        (s) => s.href?.includes('styles-') && s.media.mediaText !== 'print',
      ),
    );
    if (!styled)
      violations.push(
        `${route}: the global stylesheet was never applied (inline loader script blocked?)`,
      );
  }

  if (process.env['CSP_SKIP_SW'] !== '1') {
    // Angular registers ngsw once the app is stable (or after 30 s). The worker then re-fetches every request it
    // intercepts with fetch(), checked against the worker's own CSP (the headers of ngsw-worker.js): connect-src.
    const worker =
      context.serviceWorkers()[0] ??
      (await context.waitForEvent('serviceworker', { timeout: 45_000 }).catch(() => null));
    if (!worker) {
      violations.push('service worker never started');
    } else {
      await worker.evaluate(() => {
        self.__csp = [];
        self.addEventListener('securitypolicyviolation', (e) =>
          self.__csp.push(`${e.violatedDirective} blocked ${e.blockedURI}`),
        );
      });
      for (const route of ROUTES.slice(0, 2))
        await page.goto(base + route, { waitUntil: 'networkidle' });
      // What the worker must be able to fetch for the page: the icon font and Google avatars. The CSP check happens
      // before any network access, so this works offline too.
      const font = index.match(/https:\/\/fonts\.gstatic\.com\/[^)'"\s]+/)?.[0];
      const probes = [font, 'https://lh3.googleusercontent.com/a/check-csp'].filter(Boolean);
      await worker.evaluate(async (urls) => {
        for (const url of urls) await fetch(url, { mode: 'no-cors' }).catch(() => undefined);
        await new Promise((resolve) => setTimeout(resolve, 300));
      }, probes);
      for (const v of await worker.evaluate(() => self.__csp))
        violations.push(`service worker: ${v}`);
      const controlled = await page.evaluate(() => navigator.serviceWorker.controller != null);
      console.log(
        `check:csp service worker active, controls the page: ${controlled}, probed ${probes.length} URL(s)`,
      );
    }
  }
  await context.close();
} finally {
  await browser.close();
  server.close();
}

const unique = [...new Set(violations)];
if (unique.length) fail(`${unique.length} problem(s):\n  ${unique.join('\n  ')}`);
console.log(`check:csp OK: no CSP violation on ${ROUTES.join(', ')} with\n  ${csp}`);
