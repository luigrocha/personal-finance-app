import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

export type ProgressStatus = 'ok' | 'over-pace' | 'over-limit';

/**
 * Budget bar: `value` is the fraction used (1 = 100 %), `marker` the expected
 * fraction for today (e.g. 0.13 on the 4th of a 30-day month). The bar turns
 * red when spending runs ahead of the marker.
 */
@Component({
  selector: 'app-progress-bar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {
    class: 'pf-progress',
    role: 'progressbar',
    'aria-valuemin': '0',
    'aria-valuemax': '100',
    '[attr.aria-valuenow]': 'percent()',
    '[attr.aria-label]': 'ariaLabel()',
    '[attr.data-status]': 'status()',
  },
  template: `
    <div class="track">
      <div class="fill" [style.width.%]="fillWidth()"></div>
      @if (marker() !== null) {
        <div class="marker" [style.left.%]="markerLeft()" title="Ritmo esperado" i18n-title="@@progress.markerTitle"></div>
      }
    </div>
  `,
  styleUrl: './progress-bar.scss',
})
export class ProgressBar {
  readonly value = input.required<number>();
  readonly marker = input<number | null>(null);
  readonly ariaLabel = input<string>('');

  readonly percent = computed(() => Math.round(this.value() * 100));
  readonly fillWidth = computed(() => Math.min(100, Math.max(0, this.value() * 100)));
  readonly markerLeft = computed(() => Math.min(100, Math.max(0, (this.marker() ?? 0) * 100)));
  readonly status = computed<ProgressStatus>(() => {
    const value = this.value();
    const marker = this.marker();
    if (value > 1) return 'over-limit';
    if (marker !== null && value > marker) return 'over-pace';
    return 'ok';
  });
}
