import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, effect, inject, input, signal, untracked } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { finalize } from 'rxjs';
import { InvitationsApi } from '../../core/api/invitations.api';
import { AuditEvent } from '../../core/models';

const PAGE = 20;

/** "Historial" of the active space (ADR 0013): newest first, "Ver más" loads the next page. */
@Component({
  selector: 'app-audit-history',
  imports: [DatePipe, MatButtonModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ul class="events" data-testid="audit-list">
      @for (e of events(); track e.id) {
        <li class="event" data-testid="audit-event">
          <span class="when muted">{{ e.at | date: 'dd/MM/yyyy HH:mm' }}</span>
          <span class="what"><strong>{{ e.actor.displayName ?? systemLabel }}</strong> · {{ e.summary }}</span>
        </li>
      } @empty {
        @if (!loading()) {
          <li class="muted" i18n="@@audit.empty">Todavía no hay actividad registrada.</li>
        }
      }
    </ul>
    @if (hasMore()) {
      <button mat-stroked-button type="button" (click)="more()" [disabled]="loading()" data-testid="audit-more" i18n="@@audit.more">Ver más</button>
    }
  `,
  styles: `
    .events { list-style: none; margin: 0 0 12px; padding: 0; }
    .event { display: flex; flex-wrap: wrap; gap: 4px 12px; padding: 8px 0; }
    .event + .event { border-top: 1px solid var(--mat-sys-outline-variant); }
    .when { font: var(--mat-sys-body-small); min-width: 120px; }
    .what { flex: 1 1 240px; overflow-wrap: anywhere; }
  `,
})
export class AuditHistory {
  private readonly api = inject(InvitationsApi);

  /** Reloads from the newest entry whenever it changes (active space, or a new invitation). */
  readonly reloadKey = input<unknown>(null);

  readonly events = signal<AuditEvent[]>([]);
  readonly loading = signal(false);
  readonly hasMore = signal(false);
  protected readonly systemLabel = $localize`:@@audit.system:Sistema`;

  constructor() {
    effect(() => {
      this.reloadKey();
      untracked(() => this.load());
    });
  }

  more(): void {
    const last = this.events().at(-1);
    this.load(last?.id);
  }

  private load(before?: number): void {
    this.loading.set(true);
    this.api
      .audit(PAGE, before)
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: (page) => {
          this.events.update((list) => (before === undefined ? page : [...list, ...page]));
          this.hasMore.set(page.length === PAGE);
        },
        error: () => undefined,
      });
  }
}
