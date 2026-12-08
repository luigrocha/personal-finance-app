import { ChangeDetectionStrategy, Component, Injector, computed, effect, inject, input, output, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { RouterLink } from '@angular/router';
import { forkJoin, map } from 'rxjs';
import { AccountsApi } from '../../core/api/accounts.api';
import { BudgetsApi } from '../../core/api/budgets.api';
import { ScheduledPaymentsApi } from '../../core/api/scheduled-payments.api';
import { StatementsApi } from '../../core/api/statements.api';
import { AuthService } from '../../core/auth/auth.service';
import { PermissionsService } from '../../core/permissions/permissions.service';
import { SpaceService } from '../../core/services/space.service';
import { createAccountWithDialog } from '../../shared/components/account-dialog/create-account';
import { OnboardingCounts, onboardingSteps } from './onboarding';
import { readOnboardingFlag, writeOnboardingFlag } from './onboarding-flag';

/**
 * First-run guide on Resumen: a dismissible checklist from an empty space to a useful one. Progress comes from the
 * data itself (accounts, statements, budgets, scheduled payments), the next step carries the one primary action, and
 * hiding it is remembered per user and space. Loaded with `@defer` only when the space looks unfinished.
 */
@Component({
  selector: 'app-onboarding-checklist',
  imports: [MatButtonModule, MatIconModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (visible()) {
      <section class="card onboarding" [class.complete]="complete()" aria-labelledby="onboarding-title" data-testid="onboarding">
        <div class="head">
          <div class="titles">
            <h2 id="onboarding-title">
              @if (complete()) {
                <span i18n="@@onboarding.doneTitle">Tu espacio está listo</span>
              } @else {
                <span i18n="@@onboarding.title">Configura «{{ spaceName() }}» en {{ steps().length }} pasos</span>
              }
            </h2>
          </div>
          <button mat-icon-button type="button" class="dismiss" (click)="dismiss()" aria-label="Ocultar la guía" i18n-aria-label="@@onboarding.dismiss" data-testid="onboarding-dismiss">
            <mat-icon>close</mat-icon>
          </button>
        </div>
        <div class="progress" role="progressbar" aria-valuemin="0" [attr.aria-valuemax]="steps().length" [attr.aria-valuenow]="doneCount()" [attr.aria-valuetext]="progressText()">
          <span class="fill" [style.width.%]="(doneCount() / steps().length) * 100"></span>
        </div>
        <p class="count" data-testid="onboarding-progress">{{ progressText() }}</p>

        @if (complete()) {
          <p class="done-text" i18n="@@onboarding.doneText">Ya tienes cuentas, movimientos, topes y pagos: el resumen, el calendario y la proyección trabajan con tus datos.</p>
          <button mat-flat-button type="button" (click)="dismiss()" data-testid="onboarding-close" i18n="@@onboarding.close">Cerrar la guía</button>
        } @else {
          <ol class="steps">
            @for (step of steps(); track step.id; let i = $index) {
              <li [class.done]="step.done" [class.next]="step.id === next()?.id" [attr.data-step]="step.id" [attr.data-done]="step.done">
                <span class="mark" aria-hidden="true">
                  @if (step.done) {
                    <mat-icon>check</mat-icon>
                  } @else {
                    {{ i + 1 }}
                  }
                </span>
                <div class="body">
                  <p class="step-title">
                    {{ step.title }}
                    @if (step.done) {
                      <span class="visually-hidden" i18n="@@onboarding.stepDone">(hecho)</span>
                    }
                  </p>
                  @if (!step.done) {
                    <p class="step-text">{{ step.text }}</p>
                  }
                </div>
                @if (!step.done) {
                  <div class="action">
                    @if (step.link) {
                      @if (step.id === next()?.id) {
                        <a mat-flat-button [routerLink]="step.link" [attr.data-testid]="'onboarding-go-' + step.id">{{ step.action }}</a>
                      } @else {
                        <a mat-button [routerLink]="step.link" [attr.data-testid]="'onboarding-go-' + step.id">{{ step.action }}</a>
                      }
                    } @else {
                      @if (step.id === next()?.id) {
                        <button mat-flat-button type="button" (click)="createAccount()" [disabled]="creating()" [attr.data-testid]="'onboarding-go-' + step.id">{{ step.action }}</button>
                      } @else {
                        <button mat-button type="button" (click)="createAccount()" [disabled]="creating()" [attr.data-testid]="'onboarding-go-' + step.id">{{ step.action }}</button>
                      }
                    }
                  </div>
                }
              </li>
            }
          </ol>
        }
      </section>
    }
  `,
  styles: `
    :host { display: block; }
    .onboarding {
      padding: 20px;
      background: var(--mat-sys-surface-container-low);
      border-color: color-mix(in srgb, var(--mat-sys-primary) 35%, var(--mat-sys-outline-variant));
    }
    .head { display: flex; align-items: flex-start; gap: 8px; }
    .titles { flex: 1; min-width: 0; }
    h2 { font: var(--mat-sys-title-large); text-wrap: balance; }
    .dismiss { margin: -8px -8px 0 0; flex: none; }
    .progress { height: 6px; margin: 16px 0 6px; border-radius: 999px; background: var(--mat-sys-surface-container-highest); overflow: hidden; }
    .fill { display: block; height: 100%; border-radius: inherit; background: var(--mat-sys-primary); transition: width 250ms ease-out; }
    @media (prefers-reduced-motion: reduce) { .fill { transition: none; } }
    .count { margin: 0 0 8px; font: var(--mat-sys-body-small); color: var(--mat-sys-on-surface-variant); font-variant-numeric: tabular-nums; }
    .done-text { margin: 4px 0 16px; font: var(--mat-sys-body-medium); max-width: 60ch; }
    .steps { list-style: none; margin: 0; padding: 0; }
    li {
      display: grid;
      grid-template-columns: 32px minmax(0, 1fr);
      gap: 4px 12px;
      align-items: start;
      padding: 12px 0;
      & + li { border-top: 1px solid var(--mat-sys-outline-variant); }
      @media (min-width: 600px) {
        grid-template-columns: 32px minmax(0, 1fr) auto;
        align-items: center;
      }
    }
    .mark {
      display: inline-grid;
      place-items: center;
      width: 32px;
      height: 32px;
      border-radius: 50%;
      border: 1px solid var(--mat-sys-outline);
      color: var(--mat-sys-on-surface-variant);
      font: var(--mat-sys-label-large);
      font-variant-numeric: tabular-nums;
      box-sizing: border-box;
      mat-icon { font-size: 20px; width: 20px; height: 20px; }
    }
    li.next .mark { border-color: var(--mat-sys-primary); background: var(--mat-sys-primary); color: var(--mat-sys-on-primary); }
    li.done .mark { border-color: transparent; background: color-mix(in srgb, var(--pf-positive) 18%, transparent); color: var(--pf-positive); }
    .body { min-width: 0; }
    .step-title { margin: 6px 0 0; font: var(--mat-sys-title-small); }
    li.done .step-title { color: var(--mat-sys-on-surface-variant); text-decoration: line-through; text-decoration-color: var(--mat-sys-outline); }
    .step-text { margin: 2px 0 0; font: var(--mat-sys-body-medium); color: var(--mat-sys-on-surface-variant); max-width: 62ch; text-wrap: pretty; }
    .action { grid-column: 2; @media (min-width: 600px) { grid-column: 3; } }
    .action a, .action button { min-height: 40px; }
  `,
})
export class OnboardingChecklist {
  private readonly spaces = inject(SpaceService);
  private readonly permissions = inject(PermissionsService);
  private readonly auth = inject(AuthService);
  private readonly injector = inject(Injector);
  private readonly accountsApi = inject(AccountsApi);
  private readonly statementsApi = inject(StatementsApi);
  private readonly budgetsApi = inject(BudgetsApi);
  private readonly paymentsApi = inject(ScheduledPaymentsApi);

  /** The guide was hidden (the dashboard can drop its first-run layout). */
  readonly dismissed = output<void>();

  protected readonly creating = signal(false);
  private readonly hiddenNow = signal(false);

  readonly counts = rxResource({
    params: () => this.spaces.activeId(),
    stream: () =>
      forkJoin({
        accounts: this.accountsApi.list().pipe(map((l) => l.length)),
        statements: this.statementsApi.list().pipe(map((l) => l.length)),
        budgets: this.budgetsApi.list().pipe(map((l) => l.length)),
        payments: this.paymentsApi.list().pipe(map((l) => l.length)),
      }),
  });

  protected readonly spaceName = computed(() => this.spaces.active()?.name ?? '');
  /** Only the steps this member can do (EDIT on their section). */
  readonly steps = computed(() => {
    const counts: OnboardingCounts | undefined = this.counts.hasValue() ? this.counts.value() : undefined;
    return counts ? onboardingSteps(counts).filter((s) => this.permissions.canEdit(s.section)) : [];
  });
  readonly doneCount = computed(() => this.steps().filter((s) => s.done).length);
  readonly complete = computed(() => this.steps().length > 0 && this.doneCount() === this.steps().length);
  protected readonly next = computed(() => this.steps().find((s) => !s.done));
  protected readonly progressText = computed(() => $localize`:@@onboarding.progress:${this.doneCount()}:done: de ${this.steps().length}:total: pasos hechos`);

  /** Bumped after writing the flag, so {@link flag} reads storage again. */
  private readonly flagVersion = signal(0);
  private readonly flag = computed(() => {
    this.flagVersion();
    return readOnboardingFlag(this.auth.user()?.id, this.spaces.activeId());
  });
  /** Shown while unfinished, and once more when finished (if it was ever shown unfinished), until hidden. */
  readonly visible = computed(
    () => !this.hiddenNow() && this.flag() !== 'dismissed' && this.steps().length > 0 && (!this.complete() || this.flag() === 'started'),
  );

  constructor() {
    effect(() => {
      const userId = this.auth.user()?.id;
      const spaceId = this.spaces.activeId();
      if (userId !== undefined && spaceId !== undefined && this.steps().length && !this.complete() && this.flag() === null) {
        writeOnboardingFlag(userId, spaceId, 'started');
        this.flagVersion.update((v) => v + 1);
      }
    });
  }

  protected async createAccount(): Promise<void> {
    this.creating.set(true);
    try {
      if (await createAccountWithDialog(this.injector)) this.counts.reload();
    } finally {
      this.creating.set(false);
    }
  }

  protected dismiss(): void {
    const userId = this.auth.user()?.id;
    const spaceId = this.spaces.activeId();
    if (userId !== undefined && spaceId !== undefined) writeOnboardingFlag(userId, spaceId, 'dismissed');
    this.hiddenNow.set(true);
    this.dismissed.emit();
  }
}

/** Resumen of a fresh space: what will appear here, instead of a page of zeros (same chunk as the guide). */
@Component({
  selector: 'app-first-run-card',
  imports: [MatButtonModule, MatIconModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="card first-run" data-testid="first-run">
      <mat-icon aria-hidden="true">insights</mat-icon>
      <div>
        <h2 i18n="@@dashboard.firstRunTitle">Aquí verás tu mes normal</h2>
        <p i18n="@@dashboard.firstRunText">Saldo, meses de reserva, tasa de ahorro y tu saldo de los próximos 90 días, en R$ y US$. Aparecen en cuanto importes tu primer extracto.</p>
        @if (canImport()) {
          <a mat-stroked-button routerLink="/import" data-testid="first-run-import" i18n="@@dashboard.firstRunImport">Importar un extracto</a>
        }
      </div>
    </section>
  `,
  styles: `
    .first-run { display: flex; align-items: flex-start; gap: 16px; padding: 20px; }
    .first-run > mat-icon { flex: none; width: 40px; height: 40px; font-size: 40px; color: var(--mat-sys-primary); }
    h2 { font: var(--mat-sys-title-medium); margin-bottom: 4px; }
    p { margin: 0 0 12px; max-width: 62ch; color: var(--mat-sys-on-surface-variant); text-wrap: pretty; }
  `,
})
export class FirstRunCard {
  readonly canImport = input(false);
}
