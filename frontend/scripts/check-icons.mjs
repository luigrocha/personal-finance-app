// The icon font is loaded as a subset (only the icons the app uses, via `icon_names` in index.html).
// This check fails when a template uses an icon that is missing from that list, or the list is not sorted
// (Google Fonts requires alphabetical order). Run with `npm run check:icons` (part of `npm run lint`).
import { readFileSync, readdirSync, statSync } from 'node:fs';
import { join } from 'node:path';

const walk = (dir) =>
  readdirSync(dir).flatMap((f) => {
    const p = join(dir, f);
    return statSync(p).isDirectory() ? walk(p) : [p];
  });

const used = new Set();
for (const file of walk('src/app').filter((f) => /\.(ts|html)$/.test(f) && !f.endsWith('.spec.ts'))) {
  const s = readFileSync(file, 'utf8');
  for (const m of s.matchAll(/<mat-icon[^>]*>([\s\S]*?)<\/mat-icon>/g)) {
    const inner = m[1].trim();
    if (inner.includes('{{')) for (const q of inner.matchAll(/'([a-z][a-z0-9_]+)'/g)) used.add(q[1]);
    else if (/^[a-z][a-z0-9_]*$/.test(inner)) used.add(inner);
  }
  // Static icon inputs of our own components, e.g. <app-kpi-card icon="payments">.
  for (const m of s.matchAll(/\sicon="([a-z][a-z0-9_]+)"/g)) used.add(m[1]);
  for (const m of s.matchAll(/\bicon[A-Za-z]*\s*[:=]\s*[^,;\n]*/g)) {
    for (const q of m[0].matchAll(/'([a-z][a-z0-9_]+)'/g)) used.add(q[1]);
  }
  // Computed icon names: `fooIcon = computed(() => { ... return x ? 'a' : 'b'; })`.
  for (const m of s.matchAll(/[iI]con\w*\s*=\s*computed\(\(\)\s*=>\s*\{([\s\S]*?)\n\s*\}\);/g)) {
    for (const q of m[1].matchAll(/'([a-z][a-z0-9_]+)'/g)) used.add(q[1]);
  }
  // Lookup tables such as CATEGORY_ICONS (used through the categoryLabel:'icon' pipe).
  for (const m of s.matchAll(/_ICONS[^=]*=\s*\{([\s\S]*?)\};/g)) {
    for (const q of m[1].matchAll(/:\s*'([a-z][a-z0-9_]+)'/g)) used.add(q[1]);
  }
}
for (const word of ['icon', 'label']) used.delete(word); // pipe arguments, not icon names

const html = readFileSync('src/index.html', 'utf8');
const list = /icon_names=([a-z0-9_,]+)/.exec(html)?.[1].split(',') ?? [];
const missing = [...used].filter((n) => !list.includes(n)).sort();
const sorted = [...list].sort();
let failed = false;
if (missing.length) {
  console.error(`Icons used but missing from icon_names in src/index.html: ${missing.join(', ')}`);
  failed = true;
}
if (sorted.join(',') !== list.join(',')) {
  console.error(`icon_names must be sorted: ${sorted.join(',')}`);
  failed = true;
}
if (failed) process.exit(1);
console.log(`Icon subset OK (${list.length} icons).`);
