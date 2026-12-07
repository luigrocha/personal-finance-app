import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject } from '@angular/core';
import { rxResource, toObservable } from '@angular/core/rxjs-interop';
import { Observable, catchError, filter, firstValueFrom, map, of, race, timer } from 'rxjs';
import { API_BASE_URL } from '../config/api-base-url';
import { AccessLevel, MyPermissions, Section, SectionLevels } from '../models';
import { SpaceService } from '../services/space.service';
import { ROLE_DEFAULTS, atLeast } from './permission-model';

/** How long the route guard waits for the permissions before letting the page decide (backend is the authority). */
const READY_TIMEOUT_MS = 5000;

/**
 * The current user's permissions in the active space (ADR 0011): `GET /spaces/{id}/me`, reloaded whenever the
 * active space changes. Until it answers, the role in the space list gives the defaults, so the navigation does not
 * flicker. The UI only hides what cannot be used; the backend enforces every rule (403/404).
 */
@Injectable({ providedIn: 'root' })
export class PermissionsService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = inject(API_BASE_URL);
  private readonly spaces = inject(SpaceService);

  private readonly mine = rxResource({
    params: () => this.spaces.activeId(),
    stream: ({ params: spaceId }): Observable<(MyPermissions & { spaceId: number }) | null> =>
      this.http.get<MyPermissions>(`${this.baseUrl}/spaces/${spaceId}/me`).pipe(
        map((me) => ({ ...me, spaceId })),
        catchError(() => of(null)),
      ),
  });

  /** The loaded permissions of the active space, or undefined while loading / before a space is active. */
  readonly me = computed<MyPermissions | undefined>(() => {
    const value = this.mine.hasValue() ? this.mine.value() : null;
    return value && value.spaceId === this.spaces.activeId() ? value : undefined;
  });

  /** Effective level per section: `/me` once loaded, else the defaults of the role in the space list. */
  readonly levels = computed<SectionLevels | undefined>(() => {
    const me = this.me();
    if (me) return me.effective;
    const role = this.spaces.active()?.role;
    return role ? ROLE_DEFAULTS[role] : undefined;
  });

  /** True once `/me` answered (or failed) for the active space. */
  readonly ready = computed(() => this.spaces.activeId() !== undefined && !this.mine.isLoading());

  readonly role = computed(() => this.me()?.role ?? this.spaces.active()?.role);

  level(section: Section): AccessLevel {
    // No space known yet: nothing is hidden (pages wait for the active space anyway).
    return this.levels()?.[section] ?? 'EDIT';
  }

  can(section: Section, level: AccessLevel = 'VIEW'): boolean {
    return atLeast(this.level(section), level);
  }

  canView(section: Section): boolean {
    return this.can(section, 'VIEW');
  }

  canEdit(section: Section): boolean {
    return this.can(section, 'EDIT');
  }

  /** Reloads `/me` (after changing your own membership, for instance). */
  reload(): void {
    this.mine.reload();
  }

  private readonly ready$ = toObservable(this.ready);

  /** Resolves when the permissions of the active space are known, or after a timeout. */
  whenReady(): Promise<void> {
    return firstValueFrom(
      race(
        this.ready$.pipe(filter(Boolean)),
        timer(READY_TIMEOUT_MS).pipe(map(() => true)),
      ).pipe(map(() => undefined)),
    );
  }
}
