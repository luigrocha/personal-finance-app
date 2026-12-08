import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { rxResource, toSignal } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { finalize } from 'rxjs';
import { CategoryRulesApi } from '../../core/api/category-rules.api';
import { CATEGORIES, Category, CategoryRule } from '../../core/models';
import { NotificationService } from '../../core/services/notification.service';
import { CategoryLabelPipe } from '../../shared/pipes/category-label.pipe';
import { regexValidator } from './regex.validator';
import { EmptyState } from '../../shared/components/empty-state/empty-state';
import { PermissionsService } from '../../core/permissions/permissions.service';
import { SpaceService } from '../../core/services/space.service';

@Component({
  selector: 'app-rules-page',
  imports: [ReactiveFormsModule, MatButtonModule, MatFormFieldModule, MatIconModule, MatInputModule, MatSelectModule, CategoryLabelPipe, EmptyState],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './rules-page.html',
  styleUrl: './rules-page.scss',
})
export class RulesPage {
  /** What the member may do in the active space (ADR 0011): write actions only show with EDIT. */
  protected readonly permissions = inject(PermissionsService);
  private readonly api = inject(CategoryRulesApi);
  private readonly activeSpace = inject(SpaceService);
  private readonly notifications = inject(NotificationService);

  protected readonly categories = CATEGORIES;

  readonly rules = rxResource({ params: () => this.activeSpace.activeId(), stream: () => this.api.list(), defaultValue: [] as CategoryRule[] });
  readonly sortedRules = computed(() => [...this.rules.value()].sort((a, b) => a.priority - b.priority));

  readonly form = new FormGroup({
    pattern: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.maxLength(200), regexValidator] }),
    category: new FormControl<Category | null>(null, Validators.required),
    priority: new FormControl(100, { nonNullable: true, validators: [Validators.required, Validators.min(0), Validators.max(10_000)] }),
  });

  /** Free text to try the pattern against before saving it. */
  readonly sample = new FormControl('', { nonNullable: true });
  private readonly patternValue = toSignal(this.form.controls.pattern.valueChanges, { initialValue: '' });
  private readonly sampleValue = toSignal(this.sample.valueChanges, { initialValue: '' });

  /** null = nothing to test; otherwise whether the sample matches (case-insensitive, like the backend). */
  readonly sampleMatches = computed<boolean | null>(() => {
    const pattern = this.patternValue();
    const sample = this.sampleValue();
    if (!pattern || !sample) return null;
    try {
      return new RegExp(pattern, 'i').test(sample);
    } catch {
      return null;
    }
  });

  readonly saving = signal(false);
  /** The rule being edited: saving creates the new version and removes this one (critique M3). */
  readonly editing = signal<CategoryRule | null>(null);

  edit(rule: CategoryRule): void {
    this.editing.set(rule);
    this.form.setValue({ pattern: rule.pattern, category: rule.category, priority: rule.priority });
    // Scroll below the sticky toolbar and put the caret in the field (critique Q6).
    document.getElementById('rule-form')?.scrollIntoView({ behavior: 'smooth', block: 'center' });
    document.getElementById('rule-pattern')?.focus({ preventScroll: true });
  }

  cancelEdit(): void {
    this.editing.set(null);
    this.form.reset();
  }

  async remove(rule: CategoryRule): Promise<void> {
    this.api.delete(rule.id).subscribe({
      next: async () => {
        this.rules.update((list) => (list ?? []).filter((r) => r.id !== rule.id));
        if (await this.notifications.undoable($localize`:@@rules.deleted:Regla «${rule.pattern}:pattern:» eliminada`)) {
          this.api.create({ pattern: rule.pattern, category: rule.category, priority: rule.priority }).subscribe({
            next: (restored) => this.rules.update((list) => [...(list ?? []), restored]),
            error: () => undefined,
          });
        }
      },
      error: () => undefined,
    });
  }

  add(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const { pattern, category, priority } = this.form.getRawValue();
    this.saving.set(true);
    this.api
      .create({ pattern: pattern.trim(), category: category!, priority })
      .pipe(finalize(() => this.saving.set(false)))
      .subscribe({
        next: (rule) => {
          const replaced = this.editing();
          this.rules.update((list) => [...(list ?? []).filter((r) => r.id !== replaced?.id), rule]);
          this.editing.set(null);
          this.form.reset();
          this.sample.reset();
          if (replaced) {
            this.api.delete(replaced.id).subscribe({ error: () => this.rules.reload() });
            this.notifications.success($localize`:@@rules.updated:Regla actualizada`);
          } else {
            this.notifications.success($localize`:@@rules.created:Regla creada`);
          }
        },
        error: () => undefined,
      });
  }
}
