import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';

/**
 * One empty state for every page: what will appear here, why it matters and one way forward (the projected
 * content: a single primary action, optionally a secondary link). `kind` sets the tone: `first-use` teaches,
 * `no-results` only offers a way out, `error` asks to retry.
 */
@Component({
  selector: 'app-empty-state',
  imports: [MatIconModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'pf-empty', '[attr.data-kind]': 'kind()', '[attr.role]': "kind() === 'error' ? 'alert' : null" },
  template: `
    @if (icon()) {
      <span class="pf-empty-icon" aria-hidden="true"><mat-icon>{{ icon() }}</mat-icon></span>
    }
    <p class="pf-empty-title">{{ title() }}</p>
    @if (text()) {
      <p class="pf-empty-text">{{ text() }}</p>
    }
    <div class="pf-empty-actions"><ng-content /></div>
  `,
  styles: `
    :host {
      display: flex;
      flex-direction: column;
      align-items: center;
      gap: 8px;
      padding: 32px 16px;
      text-align: center;
    }
    :host([data-kind='no-results']) { padding: 24px 16px; }
    .pf-empty-icon {
      display: inline-grid;
      place-items: center;
      width: 56px;
      height: 56px;
      margin-bottom: 4px;
      border-radius: 50%;
      background: var(--mat-sys-secondary-container);
      color: var(--mat-sys-on-secondary-container);
    }
    :host([data-kind='error']) .pf-empty-icon { background: var(--mat-sys-error-container); color: var(--mat-sys-on-error-container); }
    .pf-empty-title { margin: 0; font: var(--mat-sys-title-medium); color: var(--mat-sys-on-surface); text-wrap: balance; }
    .pf-empty-text { margin: 0; max-width: 46ch; font: var(--mat-sys-body-medium); color: var(--mat-sys-on-surface-variant); text-wrap: pretty; }
    .pf-empty-actions { display: flex; flex-wrap: wrap; justify-content: center; gap: 8px; margin-top: 8px; }
    .pf-empty-actions:empty { display: none; }
  `,
})
export class EmptyState {
  readonly title = input.required<string>();
  readonly text = input<string | null>(null);
  readonly icon = input<string | null>(null);
  readonly kind = input<'first-use' | 'no-results' | 'error'>('first-use');
}
