import { Location, NgTemplateOutlet } from '@angular/common';
import { ChangeDetectionStrategy, Component, ElementRef, Injector, afterNextRender, computed, inject, signal, viewChild } from '@angular/core';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatToolbarModule } from '@angular/material/toolbar';
import { NavigationEnd, Router, RouterLink, RouterOutlet } from '@angular/router';
import { catchError, combineLatest, filter, from, map, of, startWith, switchMap } from 'rxjs';
import { TransactionsApi } from './core/api/transactions.api';
import { AuthService } from './core/auth/auth.service';
import { SessionBootstrap } from './core/auth/session-bootstrap';
import { initials } from './core/auth/initials';
import { UserMenu } from './core/auth/user-menu';
import { PersonaBanner } from './core/demo/persona-banner';
import { environment } from '../environments/environment';
import { LoadingService } from './core/services/loading.service';
import { PermissionsService } from './core/permissions/permissions.service';
import { SpaceService } from './core/services/space.service';
import { ShortcutReader } from './core/services/shortcuts';
import { ThemeService } from './core/services/theme.service';
import { PrerenderState } from './core/services/prerender-state';
import { NAV_GROUPS, NAV_ITEMS, NavGroup } from './nav-items';

@Component({
  selector: 'app-root',
  imports: [
    RouterOutlet,
    RouterLink,
    MatToolbarModule,
    NgTemplateOutlet,
    MatIconModule,
    MatButtonModule,
    MatProgressBarModule,
    UserMenu,
    PersonaBanner,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '(document:keydown)': 'onKey($event)' },
  templateUrl: './app.html',
  styleUrl: './app.scss',
})
export class App {
  protected readonly theme = inject(ThemeService);
  protected readonly loading = inject(LoadingService);
  protected readonly spaces = inject(SpaceService);
  protected readonly permissions = inject(PermissionsService);

  constructor() {
    // The active space must be known before any data request; pages wait for it (see SpaceService). Started in a task
    // of its own, right after the shell's first render: two shorter main-thread tasks instead of one (Total Blocking
    // Time); the route guards ask /me themselves if they run first.
    const session = inject(SessionBootstrap);
    setTimeout(() => session.start());
  }

  protected onSpaceChange(event: Event): void {
    this.spaces.select(Number((event.target as HTMLSelectElement).value));
  }
  /** Sections the member cannot see (level NONE in the active space) are not shown (ADR 0011). */
  private readonly visibleNav = computed(() => NAV_ITEMS.filter((i) => this.permissions.canView(i.section)));
  protected readonly primaryNav = computed(() => this.visibleNav().filter((i) => i.primary));
  protected readonly navGroupsShown = computed(() => NAV_GROUPS.filter((g) => this.visibleNav().some((i) => i.group === g.id)));
  protected itemsOf(group: NavGroup) {
    return this.visibleNav().filter((i) => i.group === group);
  }

  private readonly drawer = viewChild<ElementRef<HTMLDialogElement>>('drawer');

  /** The drawer's links are rendered the first time it opens (phones only), not at startup. */
  protected readonly drawerUsed = signal(false);

  /** Mobile menu: a modal <dialog> (focus trap, Esc and inert background come from the browser). */
  protected openDrawer(): void {
    const dialog = this.drawer()?.nativeElement;
    if (!dialog || dialog.open) return;
    if (this.drawerUsed()) {
      dialog.showModal();
    } else {
      this.drawerUsed.set(true);
      afterNextRender(() => dialog.showModal(), { injector: this.injector });
    }
  }

  protected closeDrawer(): void {
    this.drawer()?.nativeElement.close();
  }

  /** A click on the backdrop lands on the <dialog> itself, outside its content box. */
  protected onDrawerClick(event: MouseEvent): void {
    const dialog = event.currentTarget as HTMLDialogElement;
    const r = dialog.getBoundingClientRect();
    const outside = event.clientX < r.left || event.clientX > r.right || event.clientY < r.top || event.clientY > r.bottom;
    if (event.target === dialog && outside) dialog.close();
  }

  private readonly transactionsApi = inject(TransactionsApi);
  private readonly router = inject(Router);
  protected readonly auth = inject(AuthService);
  protected readonly initials = initials;

  private readonly url = toSignal(
    this.router.events.pipe(
      filter((e) => e instanceof NavigationEnd),
      map((e) => e.urlAfterRedirects),
    ),
    // Before the first navigation the router still says `/`: the address bar knows (a hydrated /login must start bare).
    { initialValue: this.router.navigated ? this.router.url : inject(Location).path() || '/' },
  );
  /** The current path, without query or fragment. */
  private readonly path = computed(() => this.url().split(/[?#]/)[0] || '/');

  /**
   * Active navigation entry (`/` only exactly, any other section with its sub-pages). A plain class binding instead
   * of RouterLinkActive: two navigations of ~15 links each made it a visible part of the startup cost.
   */
  protected isActive(itemPath: string): boolean {
    const path = this.path();
    return itemPath === '/' ? path === '/' : path === itemPath || path.startsWith(`${itemPath}/`);
  }

  /** /login is a full page, without navigation or toolbar. */
  protected readonly bare = computed(() => this.url().startsWith('/login'));
  private readonly injector = inject(Injector);
  private readonly shortcuts = new ShortcutReader(NAV_ITEMS);

  /** "g" + letter navigates, "?" opens the list of shortcuts (dialog loaded on demand). */
  protected onKey(event: KeyboardEvent): void {
    if (this.bare()) return;
    const action = this.shortcuts.read(event);
    if (!action) return;
    event.preventDefault();
    if (action === 'help') {
      void this.openShortcuts();
    } else {
      void this.router.navigateByUrl(action);
    }
  }

  /** Skip link: focus the page content without a router navigation to "#main". */
  protected skipToMain(event: Event): void {
    event.preventDefault();
    document.getElementById('main')?.focus();
  }

  protected async openShortcuts(): Promise<void> {
    const [{ MatDialog }, { ShortcutsDialog }] = await Promise.all([
      import('@angular/material/dialog'),
      import('./core/services/shortcuts-dialog'),
    ]);
    this.injector.get(MatDialog).open(ShortcutsDialog, { width: '420px', maxWidth: '96vw' });
  }

  /** Pending review count of the active space for the nav badge, refreshed on every navigation and space switch. */
  protected readonly reviewCount = toSignal(
    combineLatest([
      toObservable(this.spaces.activeId),
      // Prerendered demo from another day: ask again once hydrated (see PrerenderState).
      toObservable(inject(PrerenderState).refresh),
      this.router.events.pipe(
        filter((e) => e instanceof NavigationEnd),
        startWith(null),
      ),
    ]).pipe(
      // Only with a session and an active space: on /login (or before logging in) the API would answer 401.
      switchMap(([spaceId]) =>
        spaceId === undefined || this.router.url.startsWith('/login') || !this.permissions.canView('TRANSACTIONS')
          ? of(null)
          : from(this.auth.check()),
      ),
      switchMap((user) =>
        user
          ? this.transactionsApi.reviewCount().pipe(
              map((r) => r.pending),
              catchError(() => of(0)),
            )
          : of(0),
      ),
    ),
    { initialValue: 0 },
  );
  protected readonly mockMode = environment.useMocks;

  /** Icon names used here: light_mode, dark_mode (listed for the icon-font subset check). */
  protected readonly themeIcon = computed(() => {
    this.theme.mode();
    return this.theme.isDark() ? 'light_mode' : 'dark_mode';
  });
}
