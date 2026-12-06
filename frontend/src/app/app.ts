import { BreakpointObserver } from '@angular/cdk/layout';
import { ChangeDetectionStrategy, Component, Injector, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSidenavModule } from '@angular/material/sidenav';
import { MatToolbarModule } from '@angular/material/toolbar';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { catchError, filter, map, of, startWith, switchMap } from 'rxjs';
import { TransactionsApi } from './core/api/transactions.api';
import { environment } from '../environments/environment';
import { LoadingService } from './core/services/loading.service';
import { ShortcutReader } from './core/services/shortcuts';
import { ThemeService } from './core/services/theme.service';
import { NAV_GROUPS, NAV_ITEMS, NavGroup } from './nav-items';

@Component({
  selector: 'app-root',
  imports: [
    RouterOutlet,
    RouterLink,
    RouterLinkActive,
    MatToolbarModule,
    MatSidenavModule,
    MatIconModule,
    MatButtonModule,
    MatProgressBarModule,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '(document:keydown)': 'onKey($event)' },
  templateUrl: './app.html',
  styleUrl: './app.scss',
})
export class App {
  protected readonly theme = inject(ThemeService);
  protected readonly loading = inject(LoadingService);
  protected readonly navGroups = NAV_GROUPS;
  protected readonly primaryNav = NAV_ITEMS.filter((i) => i.primary);
  protected itemsOf(group: NavGroup) {
    return NAV_ITEMS.filter((i) => i.group === group);
  }

  private readonly transactionsApi = inject(TransactionsApi);
  private readonly router = inject(Router);
  private readonly injector = inject(Injector);
  private readonly shortcuts = new ShortcutReader(NAV_ITEMS);

  /** "g" + letter navigates, "?" opens the list of shortcuts (dialog loaded on demand). */
  protected onKey(event: KeyboardEvent): void {
    const action = this.shortcuts.read(event);
    if (!action) return;
    event.preventDefault();
    if (action === 'help') {
      void this.openShortcuts();
    } else {
      void this.router.navigateByUrl(action);
    }
  }

  private async openShortcuts(): Promise<void> {
    const [{ MatDialog }, { ShortcutsDialog }] = await Promise.all([
      import('@angular/material/dialog'),
      import('./core/services/shortcuts-dialog'),
    ]);
    this.injector.get(MatDialog).open(ShortcutsDialog, { width: '420px', maxWidth: '96vw' });
  }

  /** Pending review count for the nav badge, refreshed on every navigation. */
  protected readonly reviewCount = toSignal(
    this.router.events.pipe(
      filter((e) => e instanceof NavigationEnd),
      startWith(null),
      switchMap(() =>
        this.transactionsApi.reviewCount().pipe(
          map((r) => r.pending),
          catchError(() => of(0)),
        ),
      ),
    ),
    { initialValue: 0 },
  );
  protected readonly mockMode = environment.useMocks;

  protected readonly isHandset = toSignal(
    inject(BreakpointObserver)
      .observe('(max-width: 959.98px)')
      .pipe(map((state) => state.matches)),
    { initialValue: true },
  );
  /** Icon names used here: light_mode, dark_mode (listed for the icon-font subset check). */
  protected readonly themeIcon = computed(() => {
    this.theme.mode();
    return this.theme.isDark() ? 'light_mode' : 'dark_mode';
  });
}
