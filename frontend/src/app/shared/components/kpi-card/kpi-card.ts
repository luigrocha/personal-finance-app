import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';

export type KpiTone = 'neutral' | 'positive' | 'negative' | 'warning';

/** Compact metric tile: label, main value, optional secondary line (e.g. USD equivalent). */
@Component({
  selector: 'app-kpi-card',
  imports: [MatIconModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'kpi-card', '[attr.data-tone]': 'tone()' },
  template: `
    <div class="kpi-head">
      @if (icon()) {
        <mat-icon aria-hidden="true">{{ icon() }}</mat-icon>
      }
      <span class="kpi-label">{{ label() }}</span>
    </div>
    <div class="kpi-value" data-testid="kpi-value">{{ value() }}</div>
    @if (secondary()) {
      <div class="kpi-secondary">{{ secondary() }}</div>
    }
    <ng-content />
  `,
  styleUrl: './kpi-card.scss',
})
export class KpiCard {
  readonly label = input.required<string>();
  readonly value = input.required<string>();
  readonly secondary = input<string | null>(null);
  readonly icon = input<string | null>(null);
  readonly tone = input<KpiTone>('neutral');
}
