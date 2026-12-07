/**
 * Deletes the Angular service worker's *data* caches (`ngsw:<scope>:<version>:data:<group>:…`).
 *
 * `ngsw-config.json` no longer caches any API response (security review #1: authenticated financial data must
 * not outlive the session on a shared device). This is defence in depth for browsers that still hold caches
 * written by an older version of the app, or a future config that adds a data group by mistake: it runs on
 * logout and on every 401 from the API. App-shell (asset) caches are kept, so the app still opens offline.
 *
 * Never throws: `caches` is missing on insecure origins and in some tests, and a failed delete must not
 * break the logout.
 */
export async function clearServiceWorkerDataCaches(): Promise<void> {
  try {
    const storage: CacheStorage | undefined = (globalThis as { caches?: CacheStorage }).caches;
    if (!storage) return;
    const names = await storage.keys();
    await Promise.all(names.filter(isDataCache).map((name) => storage.delete(name)));
  } catch {
    // Best effort only.
  }
}

function isDataCache(name: string): boolean {
  return name.startsWith('ngsw:') && name.includes(':data:');
}
