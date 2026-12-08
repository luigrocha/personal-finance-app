import { DecimalPipe, PercentPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatMenuModule } from '@angular/material/menu';
import { EmptyState } from '../../shared/components/empty-state/empty-state';
import { filter, switchMap } from 'rxjs';
import { AssetsApi } from '../../core/api/assets.api';
import { DashboardApi } from '../../core/api/dashboard.api';
import { GoalsApi } from '../../core/api/goals.api';
import { Asset, Goal, GoalInput } from '../../core/models';
import { NotificationService } from '../../core/services/notification.service';
import { ConfirmDialog, ConfirmDialogData } from '../../shared/components/confirm-dialog/confirm-dialog';
import { ProgressBar } from '../../shared/components/progress-bar/progress-bar';
import { MoneyPipe } from '../../shared/pipes/money.pipe';
import { ContributionDialog } from './contribution-dialog';
import { GoalDialog, GoalDialogData } from './goal-dialog';
import { goalSourceLine, goalStatusLine, monthlyPlanBrl } from './goal-view';
import { PermissionsService } from '../../core/permissions/permissions.service';
import { SpaceService } from '../../core/services/space.service';

@Component({
  selector: 'app-goals-page',
  imports: [DecimalPipe, PercentPipe, MatButtonModule, MatIconModule, MatMenuModule, EmptyState, ProgressBar, MoneyPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <header class="page-header">
      <h1 i18n="@@goals.title">Metas de ahorro</h1>
      @if (permissions.canEdit('ASSETS')) {
        <button mat-flat-button type="button" (click)="open()" data-testid="add-goal">
          <mat-icon>add</mat-icon>
          <span i18n="@@goals.add">Nueva meta</span>
        </button>
      }
    </header>

    @if (goals.error()) {
<div class="card">
        <app-empty-state kind="error" icon="cloud_off" title="No se pudieron cargar las metas" i18n-title="@@goals.loadError" text="Revisa tu conexión y vuelve a intentarlo." i18n-text="@@common.retryText">
          <button mat-stroked-button type="button" (click)="goals.reload()" i18n="@@common.retry">Reintentar</button>
        </app-empty-state>
      </div>
    } @else if (goals.isLoading() && !list().length) {
<div class="card skeleton-card" aria-busy="true" aria-label="Cargando" i18n-aria-label="@@common.loadingLabel"><span class="skeleton line short"></span><span class="skeleton line big"></span><span class="skeleton line"></span><span class="skeleton line short"></span></div>
    } @else if (!list().length) {
      <div class="card" data-testid="goals-first-use">
        <app-empty-state icon="flag" title="Aún no tienes metas" i18n-title="@@goals.emptyTitle" text="Empieza por una reserva de emergencia de 3 meses de gasto: la app la mide con tu dinero de liquidez alta y te dice cuánto apartar." i18n-text="@@goals.empty">
          @if (permissions.canEdit('ASSETS')) {
            <button mat-flat-button type="button" (click)="open()" i18n="@@goals.emptyAction">Crear la primera meta</button>
          }
        </app-empty-state>
      </div>
    } @else {
      @if (plan() > 0) {
        <p class="card plan" data-testid="goals-plan">
          <mat-icon aria-hidden="true">event_repeat</mat-icon>
          <span i18n="@@goals.plan">Para llegar a tiempo a todas las metas con fecha, aparta {{ plan() | money }} por mes.</span>
        </p>
      }
      <section class="goal-grid">
        @for (g of list(); track g.id) {
          <article class="card goal" [attr.data-goal]="g.id" [class.done]="g.remaining <= 0">
            <div class="goal-head">
              <mat-icon aria-hidden="true">{{ g.kind === 'EMERGENCY' ? 'shield' : 'flag' }}</mat-icon>
              <h2>{{ g.name }}</h2>
              @if (permissions.canEdit('ASSETS')) {
              <button mat-icon-button type="button" [matMenuTriggerFor]="menu" aria-label="Opciones de la meta" i18n-aria-label="@@goals.options">
                <mat-icon>more_vert</mat-icon>
              </button>
              <mat-menu #menu="matMenu">
                <button mat-menu-item type="button" (click)="open(g)">
                  <mat-icon>edit</mat-icon><span i18n="@@common.edit">Editar</span>
                </button>
                <button mat-menu-item type="button" (click)="remove(g)">
                  <mat-icon>delete</mat-icon><span i18n="@@common.delete">Eliminar</span>
                </button>
              </mat-menu>
              }
            </div>
            <div class="amounts">
              <span class="saved" data-testid="goal-saved">{{ g.saved | money: g.currency }}</span>
              <span class="muted"><ng-container i18n="@@goals.of">de</ng-container> {{ g.target | money: g.currency }}</span>
              <span class="pct">{{ g.progress | percent: '1.0-0' }}</span>
            </div>
            <app-progress-bar [value]="g.progress" [ariaLabel]="g.name" />
            <p class="status" data-testid="goal-status">{{ status(g) }}</p>
            @if (g.kind === 'EMERGENCY' && g.monthlyExpenses) {
              <p class="muted small" i18n="@@goals.emergencyDetail">{{ g.targetMonths }} meses × {{ g.monthlyExpenses | money }} de gasto mensual (promedio de 3 meses) · lo guardado en esta meta cubre {{ g.saved / g.monthlyExpenses | number: '1.1-1' }} meses</p>
            }
            <p class="muted small">{{ source(g) }}</p>
            @if (g.savedSource === 'MANUAL' && permissions.canEdit('ASSETS')) {
              <button mat-stroked-button type="button" (click)="contribute(g)" data-testid="contribute">
                <mat-icon>savings</mat-icon>
                <span i18n="@@goals.contribute">Registrar aporte</span>
              </button>
            }
          </article>
        }
      </section>
    }
  `,
  styles: `
    .loading { display: flex; justify-content: center; padding: 48px 0; }
    .plan { display: flex; align-items: center; gap: 12px; margin: 0 0 16px; mat-icon { color: var(--mat-sys-primary); } }
    .goal-grid { display: grid; gap: var(--pf-gap); grid-template-columns: repeat(auto-fill, minmax(300px, 1fr)); }
    .goal { display: flex; flex-direction: column; gap: 8px; }
    .goal.done .saved { color: var(--pf-positive); }
    .goal-head {
      display: flex; align-items: center; gap: 8px;
      h2 { flex: 1; margin: 0; font: var(--mat-sys-title-medium); }
      > mat-icon { color: var(--mat-sys-primary); }
    }
    .amounts { display: flex; align-items: baseline; gap: 8px; font-variant-numeric: tabular-nums; }
    .saved { font: var(--mat-sys-title-large); font-weight: 600; }
    .pct { margin-left: auto; font-weight: 600; }
    .status { margin: 4px 0 0; font: var(--mat-sys-body-medium); }
    .small { font: var(--mat-sys-body-small); margin: 0; }
    button[mat-stroked-button] { align-self: flex-start; margin-top: 4px; }
  `,
})
export class GoalsPage {
  /** What the member may do in the active space (ADR 0011): write actions only show with EDIT. */
  protected readonly permissions = inject(PermissionsService);
  private readonly api = inject(GoalsApi);
  private readonly activeSpace = inject(SpaceService);
  private readonly assetsApi = inject(AssetsApi);
  private readonly dashboardApi = inject(DashboardApi);
  private readonly dialog = inject(MatDialog);
  private readonly notifications = inject(NotificationService);

  readonly goals = rxResource({ params: () => this.activeSpace.activeId(), stream: () => this.api.list(), defaultValue: [] as Goal[] });
  private readonly assets = rxResource({ params: () => this.activeSpace.activeId(), stream: () => this.assetsApi.list(), defaultValue: [] as Asset[] });
  /** Only used for the BRL/USD rate. */
  private readonly overview = rxResource({ params: () => this.activeSpace.activeId(), stream: () => this.dashboardApi.overview(3) });

  readonly list = computed(() => (this.goals.hasValue() ? this.goals.value() : []));
  readonly plan = computed(() => monthlyPlanBrl(this.list(), this.overview.hasValue() ? this.overview.value().fxUsd : null));

  protected status = goalStatusLine;
  protected source = goalSourceLine;

  open(goal: Goal | null = null): void {
    const assets = (this.assets.hasValue() ? this.assets.value() : []).filter((a) => a.type !== 'DEBT');
    this.dialog
      .open<GoalDialog, GoalDialogData, GoalInput>(GoalDialog, { data: { goal, assets }, width: '520px', maxWidth: '96vw' })
      .afterClosed()
      .pipe(
        filter((value): value is GoalInput => !!value),
        switchMap((value) => (goal ? this.api.update(goal.id, value) : this.api.create(value))),
      )
      .subscribe({
        next: () => {
          this.notifications.success($localize`:@@goals.saved:Meta guardada`);
          this.goals.reload();
        },
        error: () => undefined,
      });
  }

  contribute(goal: Goal): void {
    this.dialog
      .open<ContributionDialog, Goal, number>(ContributionDialog, { data: goal, width: '420px', maxWidth: '96vw' })
      .afterClosed()
      .pipe(
        filter((amount): amount is number => typeof amount === 'number' && amount !== 0),
        switchMap((amount) => this.api.contribute(goal.id, amount)),
      )
      .subscribe({
        next: () => {
          this.notifications.success($localize`:@@goals.contributed:Aporte registrado`);
          this.goals.reload();
        },
        error: () => undefined,
      });
  }

  remove(goal: Goal): void {
    this.dialog
      .open<ConfirmDialog, ConfirmDialogData, boolean>(ConfirmDialog, {
        data: {
          title: $localize`:@@goals.deleteTitle:Eliminar meta`,
          message: $localize`:@@goals.deleteMsg:¿Eliminar la meta "${goal.name}:name:"?`,
          confirmLabel: $localize`:@@common.delete:Eliminar`,
        },
      })
      .afterClosed()
      .pipe(
        filter(Boolean),
        switchMap(() => this.api.delete(goal.id)),
      )
      .subscribe({
        next: () => {
          this.notifications.success($localize`:@@goals.deleted:Meta eliminada`);
          this.goals.reload();
        },
        error: () => undefined,
      });
  }
}
