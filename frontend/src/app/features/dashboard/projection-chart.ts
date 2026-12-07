import { ChangeDetectionStrategy, Component, computed, input, signal } from '@angular/core';
import { Projection, ProjectionEvent } from '../../core/models';
import { formatMoney } from '../../shared/utils/format';
import { shortDate } from './projection-view';

const W = 1000;
const H = 240;
const PAD_TOP = 12;
const PAD_BOTTOM = 28;

/**
 * Expected balance as a step line, drawn as plain SVG. It is the only chart above the fold on the landing page, so
 * it must not wait for ECharts (≈ 600 KB of JavaScript): the page paints and becomes interactive sooner.
 * Pointer or arrow keys show the balance and the movements of a day.
 */
@Component({
  selector: 'app-projection-chart',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {
    class: 'projection-chart',
    tabindex: '0',
    role: 'group',
    '[attr.aria-label]': 'label()',
    '(pointermove)': 'onPointer($event)',
    '(pointerleave)': 'active.set(null)',
    '(blur)': 'active.set(null)',
    '(keydown)': 'onKey($event)',
  },
  template: `
    <svg [attr.viewBox]="viewBox" preserveAspectRatio="none" aria-hidden="true" focusable="false">
      @for (t of ticks(); track t.value) {
        <line class="grid" x1="0" [attr.x2]="w" [attr.y1]="t.y" [attr.y2]="t.y" />
      }
      <path class="area" [attr.d]="area()" />
      <path class="line" [attr.d]="line()" />
      @if (zeroY(); as z) {
        <line class="zero" x1="0" [attr.x2]="w" [attr.y1]="z" [attr.y2]="z" />
      }
      @if (active(); as a) {
        <line class="guide" [attr.x1]="a.x" [attr.x2]="a.x" [attr.y1]="padTop" [attr.y2]="h - padBottom" />
      }
    </svg>
    @for (t of ticks(); track t.value) {
      <span class="y-label" [style.top.%]="(t.y / h) * 100">{{ t.label }}</span>
    }
    @for (x of xLabels(); track x.label) {
      <span class="x-label" [style.left.%]="(x.x / w) * 100">{{ x.label }}</span>
    }
    <span
      class="dot lowest"
      [class.negative]="data().lowest.balance < 0"
      [style.left.%]="(lowestPoint().x / w) * 100"
      [style.top.%]="(lowestPoint().y / h) * 100"
    ></span>
    @if (active(); as a) {
      <span class="dot" [style.left.%]="(a.x / w) * 100" [style.top.%]="(a.y / h) * 100"></span>
      <div class="tip" [class.flip]="a.x > w * 0.6" [style.left.%]="(a.x / w) * 100" aria-live="polite">
        <strong>{{ a.date }}</strong>
        <span i18n="@@proj.tipBalance">Saldo: <b>{{ a.balance }}</b></span>
        @for (e of a.events; track e.scheduledPaymentId) {
          <span>{{ e.name }}: <b>{{ e.amountBase > 0 ? '+' : '' }}{{ money(e.amountBase) }}</b></span>
        }
      </div>
    }
  `,
  styles: `
    :host {
      position: relative;
      display: block;
      height: 240px;
      margin-left: 64px;
      outline: none;
      touch-action: pan-y;
    }
    :host(:focus-visible) { box-shadow: 0 0 0 2px var(--mat-sys-primary); border-radius: 4px; }
    svg { position: absolute; inset: 0; width: 100%; height: 100%; overflow: visible; }
    .grid { stroke: var(--mat-sys-outline-variant); stroke-width: 1; vector-effect: non-scaling-stroke; }
    .zero { stroke: var(--pf-negative, #ba1a1a); stroke-dasharray: 4 4; stroke-width: 1; vector-effect: non-scaling-stroke; }
    .line { fill: none; stroke: var(--pf-chart-1, #257de0); stroke-width: 2; vector-effect: non-scaling-stroke; }
    .area { fill: var(--pf-chart-1, #257de0); opacity: 0.08; }
    .guide { stroke: var(--mat-sys-outline); stroke-width: 1; vector-effect: non-scaling-stroke; }
    .y-label, .x-label {
      position: absolute;
      font: var(--mat-sys-label-small);
      color: var(--mat-sys-on-surface-variant);
      white-space: nowrap;
      pointer-events: none;
    }
    .y-label { right: calc(100% + 8px); transform: translateY(-50%); }
    .x-label { bottom: 0; transform: translateX(-50%); }
    .dot {
      position: absolute;
      width: 8px;
      height: 8px;
      margin: -4px 0 0 -4px;
      border-radius: 50%;
      background: var(--pf-chart-1, #257de0);
      pointer-events: none;
    }
    .dot.lowest { width: 10px; height: 10px; margin: -5px 0 0 -5px; border: 2px solid var(--mat-sys-surface); }
    .dot.negative { background: var(--pf-negative, #ba1a1a); }
    .tip {
      position: absolute;
      top: 0;
      z-index: 1;
      display: flex;
      flex-direction: column;
      gap: 2px;
      min-width: 160px;
      padding: 8px 10px;
      margin-left: 12px;
      border-radius: 8px;
      background: var(--mat-sys-inverse-surface);
      color: var(--mat-sys-inverse-on-surface);
      font: var(--mat-sys-body-small);
      pointer-events: none;
    }
    .tip.flip { transform: translateX(calc(-100% - 24px)); }
  `,
})
export class ProjectionChart {
  readonly data = input.required<Projection>();
  /** Accessible name: the sentence that summarises the projection. */
  readonly label = input<string>('');

  protected readonly w = W;
  protected readonly h = H;
  protected readonly padTop = PAD_TOP;
  protected readonly padBottom = PAD_BOTTOM;
  protected readonly viewBox = `0 0 ${W} ${H}`;
  protected readonly active = signal<{
    x: number;
    y: number;
    date: string;
    balance: string;
    events: ProjectionEvent[];
  } | null>(null);
  private readonly index = signal(-1);

  private readonly scale = computed(() => {
    const values = this.data().points.map((p) => p.balance);
    const min = Math.min(0, ...values);
    const max = Math.max(0, ...values);
    const span = max - min || 1;
    const n = Math.max(1, values.length - 1);
    return {
      x: (i: number) => (i / n) * W,
      y: (v: number) => PAD_TOP + (1 - (v - min) / span) * (H - PAD_TOP - PAD_BOTTOM),
      min,
      max,
    };
  });

  protected readonly line = computed(() => {
    const { x, y } = this.scale();
    const pts = this.data().points;
    if (!pts.length) return '';
    let d = `M0 ${y(pts[0].balance)}`;
    for (let i = 1; i < pts.length; i++) d += `H${x(i)}V${y(pts[i].balance)}`;
    return d;
  });

  protected readonly area = computed(() => {
    const line = this.line();
    return line ? `${line}H${W}V${H - PAD_BOTTOM}H0Z` : '';
  });

  protected readonly zeroY = computed(() => {
    const s = this.scale();
    return s.min < 0 ? s.y(0) : null;
  });

  protected readonly ticks = computed(() => {
    const s = this.scale();
    const values = [...new Set([s.max, (s.max + s.min) / 2, s.min])];
    return values.map((v) => ({ value: v, y: s.y(v), label: formatMoney(v, 'BRL', true) }));
  });

  protected readonly xLabels = computed(() => {
    const pts = this.data().points;
    const { x } = this.scale();
    const step = Math.max(1, Math.round((pts.length - 1) / 4));
    const out: { x: number; label: string }[] = [];
    for (let i = 0; i < pts.length; i += step) out.push({ x: x(i), label: shortDate(pts[i].date) });
    return out;
  });

  protected readonly lowestPoint = computed(() => {
    const p = this.data();
    const i = Math.max(0, p.points.findIndex((pt) => pt.date === p.lowest.date));
    const { x, y } = this.scale();
    return { x: x(i), y: y(p.lowest.balance) };
  });

  protected money(v: number): string {
    return formatMoney(v);
  }

  protected onPointer(event: PointerEvent): void {
    const rect = (event.currentTarget as HTMLElement).getBoundingClientRect();
    if (!rect.width) return;
    const n = this.data().points.length;
    this.show(Math.round(((event.clientX - rect.left) / rect.width) * (n - 1)));
  }

  protected onKey(event: KeyboardEvent): void {
    const n = this.data().points.length;
    const current = this.index() < 0 ? 0 : this.index();
    const next =
      event.key === 'ArrowRight' ? current + 1
      : event.key === 'ArrowLeft' ? current - 1
      : event.key === 'Home' ? 0
      : event.key === 'End' ? n - 1
      : event.key === 'Escape' ? -1
      : null;
    if (next === null) return;
    event.preventDefault();
    if (next < 0) {
      this.index.set(-1);
      this.active.set(null);
      return;
    }
    this.show(next);
  }

  private show(i: number): void {
    const p = this.data();
    const idx = Math.min(p.points.length - 1, Math.max(0, i));
    const point = p.points[idx];
    if (!point) return;
    const { x, y } = this.scale();
    this.index.set(idx);
    this.active.set({
      x: x(idx),
      y: y(point.balance),
      date: shortDate(point.date),
      balance: formatMoney(point.balance),
      events: p.events.filter((e) => e.date === point.date),
    });
  }
}
