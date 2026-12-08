import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, Injector, computed, effect, inject, signal, untracked } from '@angular/core';
import { rxResource, toSignal } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';
import { RouterLink } from '@angular/router';
import { finalize, startWith } from 'rxjs';
import { AccountsApi } from '../../core/api/accounts.api';
import { StatementsApi } from '../../core/api/statements.api';
import {
  Account,
  IMPORTABLE_INSTITUTIONS,
  INSTITUTION_LABELS,
  ImportableInstitution,
  StatementSummary,
} from '../../core/models';
import { NotificationService } from '../../core/services/notification.service';
import { MoneyPipe } from '../../shared/pipes/money.pipe';
import { EmptyState } from '../../shared/components/empty-state/empty-state';
import { createAccountWithDialog } from '../../shared/components/account-dialog/create-account';
import { PermissionsService } from '../../core/permissions/permissions.service';
import { SpaceService } from '../../core/services/space.service';

type ImportForm = FormGroup<{
  institution: FormControl<ImportableInstitution | null>;
  accountId: FormControl<number | null>;
  file: FormControl<File | null>;
}>;

const MAX_FILE_BYTES = 10 * 1024 * 1024;

@Component({
  selector: 'app-import-page',
  imports: [
    DatePipe,
    ReactiveFormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatIconModule,
    MatProgressBarModule,
    MatSelectModule,
    MoneyPipe,
    EmptyState,
    RouterLink,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './import-page.html',
  styleUrl: './import-page.scss',
})
export class ImportPage {
  /** What the member may do in the active space (ADR 0011): write actions only show with EDIT. */
  protected readonly permissions = inject(PermissionsService);
  private readonly accountsApi = inject(AccountsApi);
  private readonly activeSpace = inject(SpaceService);
  private readonly statementsApi = inject(StatementsApi);
  private readonly notifications = inject(NotificationService);
  private readonly fb = inject(NonNullableFormBuilder);

  protected readonly institutions = IMPORTABLE_INSTITUTIONS;
  protected readonly institutionLabels = INSTITUTION_LABELS;

  readonly form: ImportForm = this.fb.group({
    institution: new FormControl<ImportableInstitution | null>(null, Validators.required),
    accountId: new FormControl<number | null>(null, Validators.required),
    file: new FormControl<File | null>(null, Validators.required),
  });

  readonly accounts = rxResource({ params: () => this.activeSpace.activeId(), stream: () => this.accountsApi.list(), defaultValue: [] as Account[] });
  readonly statements = rxResource({ params: () => this.activeSpace.activeId(), stream: () => this.statementsApi.list(), defaultValue: [] as StatementSummary[] });

  private readonly selectedInstitution = toSignal(
    this.form.controls.institution.valueChanges.pipe(startWith(this.form.controls.institution.value)),
  );

  /** Accounts of the selected institution (all accounts if none match). */
  readonly accountOptions = computed(() => {
    const all = this.accounts.hasValue() ? this.accounts.value() : [];
    const institution = this.selectedInstitution();
    const matching = all.filter((a) => a.institution === institution);
    return matching.length ? matching : all;
  });

  readonly accountName = computed(() => {
    const names = new Map((this.accounts.hasValue() ? this.accounts.value() : []).map((a) => [a.id, a.name]));
    return (id: number) => names.get(id) ?? `#${id}`;
  });

  /**
   * Fewer clicks (design critique N5): once accounts load, an untouched form gets the only importable bank and,
   * when it leaves a single candidate, that account.
   */
  private readonly preselect = effect(() => {
    if (!this.accounts.hasValue() || this.accounts.isLoading()) return;
    const accounts = this.accounts.value();
    untracked(() => {
      const { institution, accountId } = this.form.controls;
      if (institution.dirty || accountId.dirty) return;
      if (institution.value === null) {
        const banks = new Set(accounts.map((a) => a.institution).filter((i): i is ImportableInstitution => (IMPORTABLE_INSTITUTIONS as readonly string[]).includes(i)));
        if (banks.size === 1) institution.setValue([...banks][0]);
      }
      if (accountId.value === null && this.accountOptions().length === 1) accountId.setValue(this.accountOptions()[0].id);
    });
  });

  /** Loaded and empty: a statement needs an account first. */
  readonly noAccounts = computed(() => this.accounts.hasValue() && !this.accounts.isLoading() && this.accounts.value().length === 0);
  readonly creating = signal(false);
  private readonly injector = inject(Injector);

  /** "Crear cuenta" from the empty state: the new account is preselected (with its bank, when importable). */
  async createAccount(): Promise<void> {
    this.creating.set(true);
    try {
      const account = await createAccountWithDialog(this.injector);
      if (!account) return;
      this.accounts.reload();
      const importable = (IMPORTABLE_INSTITUTIONS as readonly string[]).includes(account.institution);
      if (importable) this.form.controls.institution.setValue(account.institution as ImportableInstitution);
      this.form.controls.accountId.setValue(account.id);
    } finally {
      this.creating.set(false);
    }
  }

  readonly uploading = signal(false);
  readonly result = signal<StatementSummary | null>(null);
  readonly fileName = signal<string | null>(null);

  onFileSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0] ?? null;
    if (file && (file.size > MAX_FILE_BYTES || !/\.pdf$/i.test(file.name))) {
      this.notifications.error($localize`:@@import.invalidFile:Selecciona un PDF de hasta 10 MB.`);
      input.value = '';
      return;
    }
    this.form.controls.file.setValue(file);
    this.form.controls.file.markAsTouched();
    this.fileName.set(file?.name ?? null);
  }

  onInstitutionChange(): void {
    const options = this.accountOptions();
    if (options.length === 1) {
      this.form.controls.accountId.setValue(options[0].id);
    } else if (!options.some((a) => a.id === this.form.controls.accountId.value)) {
      this.form.controls.accountId.setValue(null);
    }
  }

  submit(): void {
    if (this.form.invalid || this.uploading()) {
      this.form.markAllAsTouched();
      return;
    }
    const { file, institution, accountId } = this.form.getRawValue();
    this.uploading.set(true);
    this.result.set(null);
    this.statementsApi
      .import(file!, institution!, accountId!)
      .pipe(finalize(() => this.uploading.set(false)))
      .subscribe({
        next: (summary) => {
          this.result.set(summary);
          this.notifications.success(
            $localize`:@@import.done:Extracto importado: ${summary.transactionCount}:count: movimientos.`,
          );
          this.statements.reload();
        },
        // The error interceptor already shows the message.
        error: () => undefined,
      });
  }
}
