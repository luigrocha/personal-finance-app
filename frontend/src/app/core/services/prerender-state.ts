import { isPlatformBrowser } from '@angular/common';
import { ApplicationRef, Injectable, PLATFORM_ID, TransferState, inject, makeStateKey, signal } from '@angular/core';

/**
 * Day (YYYY-MM-DD, local time of the machine that prerendered the page) a prerendered page was built on. Written
 * by the server config of the demo (`app.config.server.ts`), read here; absent in every other build.
 */
export const PRERENDERED_ON = makeStateKey<string>('pf.prerenderedOn');

/** Local calendar day as YYYY-MM-DD. */
export function localDay(d = new Date()): string {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

/**
 * The prerendered demo (ADR 0008, "Prerendered demo"): its first page shows the data of the day it was built,
 * replayed from the HTTP transfer cache. When that day is not today, {@link refresh} ticks once the hydrated app is
 * stable and the browser idle (the transfer cache is off by then): pages with data reload it in place, without
 * a skeleton, so the numbers become today's without a layout shift.
 */
@Injectable({ providedIn: 'root' })
export class PrerenderState {
  private readonly builtOn = isPlatformBrowser(inject(PLATFORM_ID)) ? inject(TransferState).get(PRERENDERED_ON, null) : null;
  private readonly tick = signal(0);
  /** 0, then 1 when the data shown came from a prerender of another day and should be loaded again. */
  readonly refresh = this.tick.asReadonly();

  constructor() {
    if (this.builtOn !== null && this.builtOn !== localDay()) {
      void inject(ApplicationRef)
        .whenStable()
        .then(() => whenIdle(() => this.tick.set(1)));
    }
  }
}

function whenIdle(run: () => void): void {
  const idle = (globalThis as { requestIdleCallback?: (cb: () => void, opts?: { timeout: number }) => number }).requestIdleCallback;
  if (idle) idle(run, { timeout: 2000 });
  else setTimeout(run, 200);
}
