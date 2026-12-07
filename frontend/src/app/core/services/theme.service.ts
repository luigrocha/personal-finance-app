import { isPlatformBrowser } from '@angular/common';
import { DOCUMENT, Injectable, PLATFORM_ID, effect, inject, signal } from '@angular/core';

export type ThemeMode = 'light' | 'dark' | 'system';
const STORAGE_KEY = 'pf.theme';

/** Light/dark mode via the CSS `color-scheme` property consumed by Material's `light-dark()` tokens. */
@Injectable({ providedIn: 'root' })
export class ThemeService {
  private readonly document = inject(DOCUMENT);
  readonly mode = signal<ThemeMode>(this.readStored());

  constructor() {
    // Prerendering (demo): the page must not carry the server's "system" choice; the prerendered HTML applies the
    // stored one before the first paint (`data-theme` on <html>, see app.config.server.ts and styles.scss).
    if (!isPlatformBrowser(inject(PLATFORM_ID))) return;
    effect(() => {
      const mode = this.mode();
      this.document.body.style.colorScheme = mode === 'system' ? 'light dark' : mode;
      this.document.body.dataset['theme'] = mode;
      try {
        localStorage.setItem(STORAGE_KEY, mode);
      } catch {
        /* storage unavailable (private mode) */
      }
    });
  }

  /** Effective theme, resolving `system` against the OS preference. */
  isDark(): boolean {
    const mode = this.mode();
    if (mode !== 'system') return mode === 'dark';
    return this.document.defaultView?.matchMedia?.('(prefers-color-scheme: dark)').matches ?? false;
  }

  toggle(): void {
    this.mode.set(this.isDark() ? 'light' : 'dark');
  }

  private readStored(): ThemeMode {
    try {
      const stored = localStorage.getItem(STORAGE_KEY);
      return stored === 'light' || stored === 'dark' ? stored : 'system';
    } catch {
      return 'system';
    }
  }
}
