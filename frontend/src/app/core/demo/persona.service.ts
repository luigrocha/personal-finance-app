import { Injectable, InjectionToken, Injector, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { DEMO_HOOKS } from '../../../environments/demo-hooks';
import type { DemoHooks } from '../../../environments/demo-hooks.model';
import { NAV_ITEMS } from '../../nav-items';
import { AuthService } from '../auth/auth.service';
import { PermissionsService } from '../permissions/permissions.service';
import { SpaceService } from '../services/space.service';
import { PERSONAS, PersonaKey, landingSpaceOf, personaOf, readPersona, storePersona } from './personas';

/** The mock backend hooks (null in real builds; tests provide their own). */
export const DEMO_HOOKS_TOKEN = new InjectionToken<DemoHooks | null>('DEMO_HOOKS', { providedIn: 'root', factory: () => DEMO_HOOKS });

/**
 * Demo only: "view the demo as" another member of the shared space (owner, editor, viewer), so a reviewer can see
 * the read-only pages, the hidden sections and the visible-account filter without a second login. The mock backend
 * answers as the persona; here the session, the spaces and the permissions are loaded again. Only reachable from
 * lazily loaded UI (toolbar banner, user menu, /login), and inert without mock hooks.
 */
@Injectable({ providedIn: 'root' })
export class PersonaService {
  private readonly hooks = inject(DEMO_HOOKS_TOKEN);
  private readonly injector = inject(Injector);
  private readonly auth = inject(AuthService);
  private readonly spaces = inject(SpaceService);
  private readonly permissions = inject(PermissionsService);
  private readonly router = inject(Router);

  /** True in the mock/demo builds only. */
  readonly available = this.hooks !== null;
  readonly personas = PERSONAS;
  private readonly key = signal<PersonaKey>(readPersona().key);
  readonly current = computed(() => personaOf(this.key()));
  /** Viewing the demo as someone other than the owner. */
  readonly impersonating = computed(() => this.available && this.current().key !== 'owner');
  readonly busy = signal(false);

  async switchTo(key: PersonaKey): Promise<void> {
    if (!this.hooks || this.busy()) return;
    this.busy.set(true);
    try {
      await this.hooks.setPersona(this.injector, key);
    } catch (error) {
      this.busy.set(false);
      throw error;
    }
    storePersona(key);
    try {
      // No active space for a moment: every data resource goes idle and loads again as the new persona.
      this.spaces.setSpaces([]);
      this.auth.reset();
      await this.auth.check();
      // Ana and Bruno only belong to the shared space: land there (the owner stays on it too, to compare). The new
      // user lands on their own, still empty, personal space.
      const landing = landingSpaceOf(key);
      if (landing !== null) this.spaces.select(landing);
      await firstValueFrom(this.spaces.load());
      await this.permissions.whenReady();
      await this.leaveHiddenPage();
    } finally {
      // The banner changes once the app shows the persona's data (and the live region announces it then).
      this.key.set(key);
      this.busy.set(false);
    }
  }

  /** The current page may be one the persona cannot open (Importar as a viewer, say): go to the summary. */
  private async leaveHiddenPage(): Promise<void> {
    const path = this.router.url.split(/[?#]/)[0];
    const item = NAV_ITEMS.find((i) => i.path !== '/' && (path === i.path || path.startsWith(`${i.path}/`)));
    if (item && !this.permissions.canView(item.section)) {
      await this.router.navigateByUrl('/');
    }
  }
}
