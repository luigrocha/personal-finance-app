import { PercentPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, linkedSignal, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatChipsModule } from '@angular/material/chips';
import { MatDialog } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatMenuModule } from '@angular/material/menu';
import { EmptyState } from '../../shared/components/empty-state/empty-state';
import { MatSelectModule } from '@angular/material/select';
import { filter, switchMap } from 'rxjs';
import { DashboardApi } from '../../core/api/dashboard.api';
import { TripsApi } from '../../core/api/trips.api';
import { Trip, TripExpense, TripInput } from '../../core/models';
import { NotificationService } from '../../core/services/notification.service';
import { ConfirmDialog, ConfirmDialogData } from '../../shared/components/confirm-dialog/confirm-dialog';
import { ProgressBar } from '../../shared/components/progress-bar/progress-bar';
import { MoneyPipe } from '../../shared/pipes/money.pipe';
import { TripDialog } from './trip-dialog';
import { defaultExpenseDate, shortDay, tripSpentLine, tripStatusLine } from './trip-view';
import { PermissionsService } from '../../core/permissions/permissions.service';
import { SpaceService, inSpace } from '../../core/services/space.service';

const todayIso = () => {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
};

@Component({
  selector: 'app-trips-page',
  imports: [
    PercentPipe, ReactiveFormsModule, MatButtonModule, MatChipsModule, MatFormFieldModule, MatIconModule, MatInputModule,
    MatMenuModule, EmptyState, MatSelectModule, MoneyPipe, ProgressBar,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <header class="page-header">
      <h1 i18n="@@trips.title">Viajes</h1>
      @if (permissions.canEdit('PLANNING') && list().length) {
        <button mat-flat-button type="button" (click)="openTrip()" data-testid="add-trip">
          <mat-icon>add</mat-icon><span i18n="@@trips.add">Nuevo viaje</span>
        </button>
      }
    </header>

    @if (trips.error()) {
<div class="card">
        <app-empty-state kind="error" icon="cloud_off" title="No se pudieron cargar los viajes" i18n-title="@@trips.loadError" text="Revisa tu conexión y vuelve a intentarlo." i18n-text="@@common.retryText">
          <button mat-stroked-button type="button" (click)="trips.reload()" i18n="@@common.retry">Reintentar</button>
        </app-empty-state>
      </div>
    } @else if (trips.isLoading() && !list().length) {
<div class="card skeleton-card" aria-busy="true" aria-label="Cargando" i18n-aria-label="@@common.loadingLabel"><span class="skeleton line short"></span><span class="skeleton line big"></span><span class="skeleton line"></span><span class="skeleton line short"></span></div>
    } @else if (!list().length) {
      <div class="card" data-testid="trips-first-use">
        <app-empty-state icon="flight_takeoff" title="Planifica tu próximo viaje" i18n-title="@@trips.emptyTitle" text="Ponle un tope por rubro (comida, transporte, regalos) y anota los gastos mientras viajas: te avisa si un rubro va más rápido que los días." i18n-text="@@trips.empty">
          @if (permissions.canEdit('PLANNING')) {
            <button mat-flat-button type="button" (click)="openTrip()" i18n="@@trips.emptyAction">Crear un viaje</button>
          } @else {
            <p class="muted small" data-testid="trips-read-only" i18n="@@trips.readOnly">Aún no hay viajes en este espacio. Tu rol es de solo lectura: quien edita Planificación puede crearlos.</p>
          }
        </app-empty-state>
      </div>
    } @else {
      @if (list().length > 1) {
        <mat-chip-listbox class="picker" aria-label="Viaje" i18n-aria-label="@@trips.picker" [value]="selectedId()" (change)="selectedId.set($event.value)">
          @for (t of list(); track t.id) {
            <mat-chip-option [value]="t.id">{{ t.name }}</mat-chip-option>
          }
        </mat-chip-listbox>
      }
      @if (trip(); as t) {
        <section class="card summary" data-testid="trip-summary">
          <div class="head">
            <div>
              <h2>{{ t.name }}</h2>
              <p class="muted">{{ range(t) }} · {{ status(t) }}</p>
            </div>
            @if (permissions.canEdit('PLANNING')) {
            <button mat-icon-button type="button" [matMenuTriggerFor]="menu" aria-label="Opciones del viaje" i18n-aria-label="@@trips.options">
              <mat-icon>more_vert</mat-icon>
            </button>
            <mat-menu #menu="matMenu">
              <button mat-menu-item type="button" (click)="openTrip(t)"><mat-icon>edit</mat-icon><span i18n="@@common.edit">Editar</span></button>
              <button mat-menu-item type="button" (click)="removeTrip(t)"><mat-icon>delete</mat-icon><span i18n="@@common.delete">Eliminar</span></button>
            </mat-menu>
            }
          </div>
          <p class="spent" data-testid="trip-spent">{{ spentLine(t) }}</p>
          <app-progress-bar [value]="t.limit ? t.spent / t.limit : 0" [marker]="t.status === 'ONGOING' ? t.expectedShare : null" [ariaLabel]="t.name" />
        </section>

        <div class="two-col">
          <section class="card">
            <h2 i18n="@@trips.byLine">Por rubro</h2>
            <ul class="lines">
              @for (l of t.lines; track l.id) {
                <li [attr.data-line]="l.name" [class.over]="l.overPace">
                  <div class="row">
                    <span class="name">{{ l.name }}</span>
                    <span class="nums">{{ l.spent | money: t.currency }} / {{ l.limit | money: t.currency }}</span>
                  </div>
                  <app-progress-bar [value]="l.share" [marker]="t.status === 'ONGOING' ? t.expectedShare : null" [ariaLabel]="l.name" />
                  @if (l.overPace) {
                    <span class="warn small" data-testid="over-pace" i18n="@@trips.overPace">Vas más rápido de lo planeado: llevas {{ l.share | percent: '1.0-0' }} del tope</span>
                  } @else {
                    <span class="muted small" i18n="@@trips.left">Quedan {{ l.remaining | money: t.currency }}</span>
                  }
                </li>
              }
            </ul>
          </section>

          <section class="card">
            @if (permissions.canEdit('PLANNING')) {
            <h2 i18n="@@trips.addExpense">Anotar un gasto</h2>
            <form [formGroup]="expenseForm" (ngSubmit)="addExpense(t)" class="expense-form">
              <mat-form-field appearance="outline" subscriptSizing="dynamic">
                <mat-label i18n="@@trips.line">Rubro</mat-label>
                <mat-select formControlName="lineId" data-testid="expense-line">
                  @for (l of t.lines; track l.id) {
                    <mat-option [value]="l.id">{{ l.name }}</mat-option>
                  }
                </mat-select>
              </mat-form-field>
              <mat-form-field appearance="outline" subscriptSizing="dynamic">
                <mat-label i18n="@@trips.amount">Monto</mat-label>
                <span matTextPrefix>{{ t.currency === 'USD' ? 'US$' : 'R$' }}&nbsp;</span>
                <input matInput type="number" inputmode="decimal" min="0.01" step="0.01" formControlName="amount" data-testid="expense-amount" />
              </mat-form-field>
              <mat-form-field appearance="outline" subscriptSizing="dynamic">
                <mat-label i18n="@@trips.what">Qué fue</mat-label>
                <input matInput formControlName="description" maxlength="255" data-testid="expense-description" />
              </mat-form-field>
              <mat-form-field appearance="outline" subscriptSizing="dynamic">
                <mat-label i18n="@@trips.date">Fecha</mat-label>
                <input matInput type="date" formControlName="date" [min]="t.startDate" [max]="t.endDate" />
              </mat-form-field>
              <button mat-flat-button type="submit" [disabled]="saving()" data-testid="expense-save">
                <mat-icon>add</mat-icon><span i18n="@@trips.save">Anotar</span>
              </button>
            </form>
            }

            <h3 i18n="@@trips.recent">Gastos anotados</h3>
            @if (!expenseList().length) {
              <p class="muted small" i18n="@@trips.noExpenses">Todavía no anotaste gastos.</p>
            }
            <ul class="expenses">
              @for (e of expenseList(); track e.id) {
                <li [attr.data-expense]="e.id">
                  <span class="when muted">{{ day(e.date) }}</span>
                  <span class="what">{{ e.description }} <span class="muted small">· {{ e.lineName }}</span></span>
                  <span class="amt">{{ e.amount | money: t.currency }}</span>
                  @if (permissions.canEdit('PLANNING')) {
                    <button mat-icon-button type="button" (click)="removeExpense(t, e)" [attr.aria-label]="'Borrar ' + e.description"><mat-icon>delete</mat-icon></button>
                  }
                </li>
              }
            </ul>
          </section>
        </div>
      }
    }
  `,
  styles: `
    .loading { display: flex; justify-content: center; padding: 48px 0; }
    .picker { margin-bottom: 12px; display: block; }
    .summary { margin-bottom: var(--pf-gap); }
    .head { display: flex; align-items: flex-start; justify-content: space-between; h2 { margin: 0; font: var(--mat-sys-title-large); } p { margin: 4px 0 0; } }
    .spent { font: var(--mat-sys-body-large); margin: 12px 0 8px; font-variant-numeric: tabular-nums; }
    .two-col { display: grid; gap: var(--pf-gap); grid-template-columns: repeat(auto-fit, minmax(320px, 1fr)); }
    h2 { font: var(--mat-sys-title-medium); margin: 0 0 12px; }
    h3 { font: var(--mat-sys-title-small); margin: 16px 0 8px; }
    .lines, .expenses { list-style: none; margin: 0; padding: 0; }
    .lines li { display: flex; flex-direction: column; gap: 4px; padding: 8px 0; }
    .lines .row { display: flex; justify-content: space-between; gap: 8px; }
    .nums { font-variant-numeric: tabular-nums; }
    .small { font: var(--mat-sys-body-small); }
    .warn { color: var(--pf-negative); }
    .expense-form { display: grid; grid-template-columns: 1fr 1fr; gap: 16px 12px; margin-top: 8px; align-items: start; button { grid-column: 1 / -1; justify-self: start; } }
    .expenses li { display: grid; grid-template-columns: 56px 1fr auto auto; align-items: center; gap: 8px; border-bottom: 1px solid var(--mat-sys-outline-variant); }
    .amt { font-variant-numeric: tabular-nums; }
  `,
})
export class TripsPage {
  /** What the member may do in the active space (ADR 0011): write actions only show with EDIT. */
  protected readonly permissions = inject(PermissionsService);
  private readonly api = inject(TripsApi);
  private readonly activeSpace = inject(SpaceService);
  private readonly dashboardApi = inject(DashboardApi);
  private readonly dialog = inject(MatDialog);
  private readonly notifications = inject(NotificationService);

  readonly trips = rxResource({ params: () => this.activeSpace.activeId(), stream: () => this.api.list(), defaultValue: [] as Trip[] });
  readonly list = computed(() => (this.trips.hasValue() ? this.trips.value() : []));
  /** First ongoing trip, else the next upcoming one, else the most recent. */
  readonly selectedId = linkedSignal<Trip[], number | null>({
    source: this.list,
    computation: (trips, previous) => {
      if (previous?.value && trips.some((t) => t.id === previous.value)) return previous.value;
      return (trips.find((t) => t.status === 'ONGOING') ?? [...trips].reverse().find((t) => t.status === 'UPCOMING') ?? trips[0])?.id ?? null;
    },
  });
  readonly trip = computed(() => this.list().find((t) => t.id === this.selectedId()) ?? null);
  readonly expenses = rxResource({
    params: () => inSpace(this.activeSpace.activeId(), this.selectedId() ?? undefined),
    stream: ({ params }) => this.api.expenses(params.value),
  });
  readonly expenseList = computed<TripExpense[]>(() => (this.expenses.hasValue() ? this.expenses.value() : []));
  private readonly overview = rxResource({ params: () => this.activeSpace.activeId(), stream: () => this.dashboardApi.overview(3) });
  private readonly fxUsd = computed(() => (this.overview.hasValue() ? this.overview.value().fxUsd : null));
  readonly saving = signal(false);

  readonly expenseForm = new FormGroup({
    lineId: new FormControl<number | null>(null, Validators.required),
    amount: new FormControl<number | null>(null, [Validators.required, Validators.min(0.01)]),
    description: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    date: new FormControl(todayIso(), { nonNullable: true, validators: [Validators.required] }),
  });

  protected status = tripStatusLine;
  protected day = shortDay;
  protected spentLine = (t: Trip) => tripSpentLine(t, this.fxUsd());
  protected range = (t: Trip) => `${shortDay(t.startDate)} – ${shortDay(t.endDate)}`;

  addExpense(t: Trip): void {
    const v = this.expenseForm.getRawValue();
    if (!v.lineId) this.expenseForm.controls.lineId.setValue(t.lines[0]?.id ?? null);
    if (this.expenseForm.invalid) {
      this.expenseForm.markAllAsTouched();
      return;
    }
    const date = v.date < t.startDate || v.date > t.endDate ? defaultExpenseDate(t, todayIso()) : v.date;
    this.saving.set(true);
    this.api
      .addExpense(t.id, { lineId: this.expenseForm.controls.lineId.value!, date, description: v.description.trim(), amount: Math.round((v.amount ?? 0) * 100) / 100 })
      .subscribe({
        next: (updated) => {
          this.saving.set(false);
          this.replaceTrip(updated);
          this.expenses.reload();
          this.expenseForm.patchValue({ amount: null, description: '' });
          this.expenseForm.markAsUntouched();
          this.notifications.success($localize`:@@trips.added:Gasto anotado`);
        },
        error: () => this.saving.set(false),
      });
  }

  /** Deletes at once (cheap to redo), with "Deshacer" in the snackbar that adds the same expense back. */
  removeExpense(t: Trip, e: TripExpense): void {
    this.api.deleteExpense(t.id, e.id).subscribe({
      next: async (updated) => {
        this.replaceTrip(updated);
        this.expenses.reload();
        if (await this.notifications.undoable($localize`:@@trips.expenseDeleted:Gasto «${e.description}:name:» borrado`)) {
          this.api.addExpense(t.id, { lineId: e.lineId, date: e.date, description: e.description, amount: e.amount }).subscribe({
            next: (restored) => {
              this.replaceTrip(restored);
              this.expenses.reload();
            },
            error: () => undefined,
          });
        }
      },
      error: () => undefined,
    });
  }

  openTrip(trip: Trip | null = null): void {
    this.dialog
      .open<TripDialog, Trip | null, TripInput>(TripDialog, { data: trip, width: '560px', maxWidth: '96vw' })
      .afterClosed()
      .pipe(
        filter((v): v is TripInput => !!v),
        switchMap((v) => (trip ? this.api.update(trip.id, v) : this.api.create(v))),
      )
      .subscribe({
        next: (saved) => {
          this.notifications.success($localize`:@@trips.saved:Viaje guardado`);
          this.selectedId.set(saved.id);
          this.trips.reload();
        },
        error: () => undefined,
      });
  }

  removeTrip(t: Trip): void {
    this.dialog
      .open<ConfirmDialog, ConfirmDialogData, boolean>(ConfirmDialog, {
        data: {
          title: $localize`:@@trips.deleteTitle:Eliminar viaje`,
          message: $localize`:@@trips.deleteMsg:¿Eliminar "${t.name}:name:" y sus gastos?`,
          confirmLabel: $localize`:@@common.delete:Eliminar`,
        },
      })
      .afterClosed()
      .pipe(
        filter(Boolean),
        switchMap(() => this.api.delete(t.id)),
      )
      .subscribe({ next: () => this.trips.reload(), error: () => undefined });
  }

  private replaceTrip(updated: Trip): void {
    this.trips.set(this.list().map((t) => (t.id === updated.id ? updated : t)));
  }
}
