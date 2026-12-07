import { Injectable, Injector, effect, inject, untracked } from '@angular/core';
import { environment } from '../../../environments/environment';
import { PermissionsService } from '../permissions/permissions.service';
import { SpaceService } from '../services/space.service';
import { AuthService } from './auth.service';
import { readSessionHint, writeSessionHint } from './session-hint';

/**
 * Starts the session: who am I (`/me`), my spaces (`/spaces`) and my permissions in the active space
 * (`/spaces/{id}/me`). Every data request waits for the active space, and the route guards for the permissions.
 *
 * When a session is plausible (the demo, or a {@link readSessionHint session hint} from the last visit) the three
 * requests run in parallel instead of one after another: one round trip before the first data request instead of
 * three. The parallel ones are quiet "probes": a 401 there does not redirect (the auth guard decides on `/me`), and
 * a failed probe is simply asked again once `/me` confirms the session.
 */
@Injectable({ providedIn: 'root' })
export class SessionBootstrap {
  private readonly auth = inject(AuthService);
  private readonly spaces = inject(SpaceService);
  private readonly permissions = inject(PermissionsService);
  private readonly injector = inject(Injector);
  private started = false;

  start(): void {
    if (this.started) return;
    this.started = true;
    void this.auth.check();
    if (environment.useMocks || readSessionHint() !== null) {
      this.spaces.prefetch();
      const likely = this.spaces.likelyActiveId();
      if (likely !== null) this.permissions.prefetch(likely);
    }
    // Spaces follow the session: loaded when a user logs in (also dev login, without a page reload), cleared on logout.
    effect(
      () => {
        const userId = this.auth.user()?.id;
        untracked(() => {
          if (userId !== undefined) {
            void this.spaces.loadForSession();
          } else if (this.auth.isAnonymous()) {
            this.spaces.setSpaces([]);
          }
        });
      },
      { injector: this.injector },
    );
    // Next visit: the space to ask permissions for while `/me` is still on its way.
    effect(
      () => {
        const spaceId = this.spaces.activeId();
        if (spaceId !== undefined && this.auth.isAuthenticated()) writeSessionHint(spaceId);
      },
      { injector: this.injector },
    );
  }
}
