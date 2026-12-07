import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable, catchError, firstValueFrom, map, of, tap } from 'rxjs';
import { sessionProbeContext } from '../auth/auth.interceptor';
import { readSessionHint } from '../auth/session-hint';
import { API_BASE_URL } from '../config/api-base-url';
import { Space } from '../models';

const STORAGE_KEY = 'pf.space';

/**
 * Spaces of the current user and the active one (ADR 0010). Every data API builds its URLs as
 * `${apiBaseUrl}/spaces/${activeId}/...`, and data resources use {@link activeId} as (part of) their params, so
 * they stay idle until the spaces are loaded and reload when the user switches space.
 *
 * The active space lives here, not in the route (deliberate: no `/s/:spaceId` prefix in the frontend). The choice
 * is remembered in localStorage; a stored id that is no longer one of the user's spaces falls back to the
 * personal space.
 */
@Injectable({ providedIn: 'root' })
export class SpaceService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = inject(API_BASE_URL);
  private readonly chosen = signal<number | null>(readStored());
  private readonly list = signal<Space[]>([]);

  readonly spaces = this.list.asReadonly();
  readonly active = computed<Space | undefined>(() => {
    const all = this.list();
    const chosen = this.chosen();
    return all.find((s) => s.id === chosen) ?? all.find((s) => s.personal) ?? all[0];
  });
  /** Undefined until the spaces are loaded: resources keyed on it do not fire before that. */
  readonly activeId = computed(() => this.active()?.id);

  /** The bootstrap request sent in parallel with `/me` (see {@link prefetch}), until the session claims it. */
  private probe: Promise<boolean> | null = null;

  /** Loads `GET /spaces`; call again after login or after creating/deleting a space. */
  load(): Observable<Space[]> {
    return this.http.get<Space[]>(`${this.baseUrl}/spaces`).pipe(
      tap((spaces) => this.setSpaces(spaces)),
      catchError(() => of(this.list())),
    );
  }

  /**
   * Bootstrap, when a session is plausible: asks for the spaces before `GET /me` answered, so the two run in
   * parallel. A 401 here is quiet (no redirect, no snackbar): `/me` and the auth guard decide.
   */
  prefetch(): void {
    this.probe = firstValueFrom(
      this.http.get<Space[]>(`${this.baseUrl}/spaces`, { context: sessionProbeContext() }).pipe(
        tap((spaces) => this.setSpaces(spaces)),
        map(() => true),
        catchError(() => of(false)),
      ),
    );
  }

  /** Loads the spaces of the session that just started, reusing the bootstrap request when it answered. */
  async loadForSession(): Promise<void> {
    const probe = this.probe;
    this.probe = null;
    if (probe && (await probe)) return;
    await firstValueFrom(this.load());
  }

  /** The space most likely to become active (stored choice, else the last session's), before the list is known. */
  likelyActiveId(): number | null {
    return this.chosen() ?? readSessionHint();
  }

  setSpaces(spaces: Space[]): void {
    this.list.set(spaces);
  }

  select(id: number): void {
    this.chosen.set(id);
    try {
      localStorage.setItem(STORAGE_KEY, String(id));
    } catch {
      /* storage unavailable (private mode) */
    }
  }

  /** `${apiBaseUrl}/spaces/${activeId}${path}`; fails loudly if called before the spaces are loaded. */
  url(path: string): string {
    const id = this.activeId();
    if (id === undefined) {
      throw new Error('No active space yet: wait for SpaceService.activeId() before calling a data API');
    }
    return `${this.baseUrl}/spaces/${id}${path}`;
  }

  /** Number of spaces the user belongs to (the switcher only shows with 2+). */
  readonly count = computed(() => this.list().length);

  /** Convenience for one-off loads that do not care about the result. */
  loadOnce(): void {
    this.load().pipe(map(() => undefined)).subscribe();
  }
}

function readStored(): number | null {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    const id = raw === null ? NaN : Number(raw);
    return Number.isInteger(id) ? id : null;
  } catch {
    return null;
  }
}

/**
 * Params for a data resource that waits for the active space and reloads when it changes: `undefined` (resource
 * idle) until a space is active or while `params` itself is undefined; otherwise `params` tagged with the space.
 */
export function inSpace<T>(spaceId: number | undefined, params: T): { spaceId: number; value: NonNullable<T> } | undefined {
  return spaceId === undefined || params === undefined || params === null ? undefined : { spaceId, value: params as NonNullable<T> };
}
