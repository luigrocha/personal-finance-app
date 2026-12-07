import { ChangeDetectionStrategy, Component, ElementRef, inject, input, model } from '@angular/core';

export interface SegmentOption<T> {
  value: T;
  label: string;
  /** Extra text shown only on wide screens. */
  wideLabel?: string;
  testId?: string;
}

/**
 * Single-choice segmented control (WAI-ARIA radio group: roving tabindex, arrow keys, Home/End).
 * Replaces mat-button-toggle on the landing page, which pulls the whole of @angular/forms into the initial bundle.
 */
@Component({
  selector: 'app-segmented',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { role: 'radiogroup', '[attr.aria-label]': 'ariaLabel() || null', '[attr.aria-labelledby]': 'labelledBy() || null', '(keydown)': 'onKey($event)' },
  template: `
    @for (o of options(); track o.value) {
      <button
        type="button"
        role="radio"
        [attr.aria-checked]="o.value === value()"
        [attr.tabindex]="o.value === value() ? 0 : -1"
        [attr.data-testid]="o.testId ?? null"
        [class.selected]="o.value === value()"
        (click)="value.set(o.value)"
      >
        {{ o.label }}@if (o.wideLabel) {<span class="wide-only">{{ o.wideLabel }}</span>}
      </button>
    }
  `,
  styles: `
    :host {
      display: inline-flex;
      border: 1px solid var(--mat-sys-outline);
      border-radius: 20px;
      overflow: hidden;
      height: var(--segmented-height, 40px);
    }
    button {
      flex: 1 0 auto;
      min-width: var(--segmented-min-width, 0);
      padding: 0 16px;
      border: 0;
      background: transparent;
      color: var(--mat-sys-on-surface);
      font: var(--mat-sys-label-large);
      cursor: pointer;
      white-space: nowrap;
    }
    button + button { border-left: 1px solid var(--mat-sys-outline); }
    button:hover { background: color-mix(in srgb, var(--mat-sys-on-surface) 8%, transparent); }
    button:focus-visible { outline: 2px solid var(--mat-sys-primary); outline-offset: -3px; }
    button.selected { background: var(--mat-sys-secondary-container); color: var(--mat-sys-on-secondary-container); }
    .wide-only { display: none; }
    @media (min-width: 600px) { .wide-only { display: inline; } }
  `,
})
export class Segmented<T> {
  readonly options = input.required<readonly SegmentOption<T>[]>();
  readonly value = model.required<T>();
  readonly ariaLabel = input<string>('');
  readonly labelledBy = input<string>('');

  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  protected onKey(event: KeyboardEvent): void {
    const opts = this.options();
    const current = opts.findIndex((o) => o.value === this.value());
    const last = opts.length - 1;
    const next =
      event.key === 'ArrowRight' || event.key === 'ArrowDown' ? (current >= last ? 0 : current + 1)
      : event.key === 'ArrowLeft' || event.key === 'ArrowUp' ? (current <= 0 ? last : current - 1)
      : event.key === 'Home' ? 0
      : event.key === 'End' ? last
      : -1;
    if (next < 0) return;
    event.preventDefault();
    this.value.set(opts[next].value);
    this.host.nativeElement.querySelectorAll('button').item(next)?.focus();
  }
}
