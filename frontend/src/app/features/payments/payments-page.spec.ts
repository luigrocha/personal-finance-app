import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { of } from 'rxjs';
import { aMonthSummary, someAssets } from '../../../testing/fixtures';
import { API_BASE_URL } from '../../core/config/api-base-url';
import { PayInput, PaymentRecord, ScheduledPayment } from '../../core/models';
import { NotificationService } from '../../core/services/notification.service';
import { ConfirmDialog } from '../../shared/components/confirm-dialog/confirm-dialog';
import { currentYearMonth, shiftYearMonth } from '../../shared/utils/format';
import { PayDialog } from './pay-dialog';
import { PaymentsPage } from './payments-page';
import { provideActiveSpace } from '../../../testing/space';
import { TestPermissions } from '../../../testing/permissions';
import { PermissionsService } from '../../core/permissions/permissions.service';

const month = currentYearMonth();
const PAYMENTS: ScheduledPayment[] = [
  { id: 1, name: 'Salario Demo', dayOfMonth: 5, amount: 12000, currency: 'BRL', accountId: null, type: 'INCOME' },
  { id: 3, name: 'Arriendo', dayOfMonth: 10, amount: 3200, currency: 'BRL', accountId: null, type: 'RENT' },
  { id: 6, name: 'Luz', dayOfMonth: 18, amount: 210.3, currency: 'BRL', accountId: null, type: 'UTILITY' },
];
const record = (id: number, scheduledPaymentId: number, paidOn: string, amount: number, fromAssetId: number | null = null): PaymentRecord => ({
  id,
  scheduledPaymentId,
  name: PAYMENTS.find((p) => p.id === scheduledPaymentId)!.name,
  period: month,
  paidOn,
  amount,
  currency: 'BRL',
  fromAssetId,
  note: null,
});
const RECORDS = [record(101, 1, `${month}-05`, 12000), record(103, 3, `${month}-06`, 3200, 1)];

describe('PaymentsPage', () => {
  let fixture: ComponentFixture<PaymentsPage>;
  let http: HttpTestingController;
  let el: HTMLElement;
  const notifications = { success: vi.fn(), error: vi.fn() };
  const dialog = { open: vi.fn() };
  const dialogResult = (value: unknown) => dialog.open.mockReturnValueOnce({ afterClosed: () => of(value) });

  beforeEach(async () => {
    notifications.success.mockReset();
    dialog.open.mockReset();
    TestBed.configureTestingModule({
      imports: [PaymentsPage],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: API_BASE_URL, useValue: '/api' },
        provideActiveSpace(),
        { provide: NotificationService, useValue: notifications },
        { provide: MatDialog, useValue: dialog },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(PaymentsPage);
    el = fixture.nativeElement;
    fixture.detectChanges();
    http.expectOne('/api/spaces/1/scheduled-payments').flush(PAYMENTS);
    http.expectOne('/api/spaces/1/accounts').flush([]);
    http.expectOne('/api/spaces/1/assets').flush(someAssets());
    http.expectOne(`/api/spaces/1/payment-records?month=${month}`).flush(RECORDS);
    http.expectOne(`/api/spaces/1/dashboard/month?month=${month}`).flush(aMonthSummary({ fxUsd: 5 }));
    await fixture.whenStable();
  });

  afterEach(() => http.verify());

  const row = (name: string) =>
    Array.from(el.querySelectorAll<HTMLElement>('[data-testid="payment-row"]')).find((r) => r.textContent?.includes(name))!;
  const chip = (name: string) => row(name).querySelector('[data-testid="status-chip"]');

  it('shows a status chip per payment with paid / received / pending wording', () => {
    const dd = (iso: string) => `${iso.slice(8, 10)}/${iso.slice(5, 7)}`;
    expect(chip('Arriendo')?.textContent?.trim()).toBe(`✓ Pagado ${dd(`${month}-06`)}`);
    expect(chip('Arriendo')?.classList).toContain('paid');
    expect(chip('Salario')?.textContent?.trim()).toBe(`✓ Recibido ${dd(`${month}-05`)}`);
    expect(chip('Luz')?.textContent?.trim()).toBe('Pendiente');
    expect(chip('Luz')?.classList).not.toContain('paid');
    expect(row('Luz').querySelector('[data-testid="mark-paid"]')?.textContent).toContain('Marcar como pagado');
    expect(row('Arriendo').querySelector('[data-testid="undo"]')?.textContent).toContain('Deshacer');
  });

  it('shows paid vs pending totals in R$ and US$', () => {
    const paid = el.querySelector('[data-testid="total-paid"]')!.textContent!;
    expect(paid).toContain('Pagado (1 de 2)');
    expect(paid).toContain('R$ 3.200,00');
    expect(paid).toContain('US$ 640,00');
    const pending = el.querySelector('[data-testid="total-pending"]')!.textContent!;
    expect(pending).toContain('R$ 210,30');
    expect(pending).toContain('US$ 42,06');
    expect(el.querySelector('[data-testid="total-received"]')!.textContent).toContain('R$ 12.000,00');
  });

  it('loads the records of the month chosen in the month selector', async () => {
    el.querySelector<HTMLButtonElement>('app-month-picker button')!.click();
    fixture.detectChanges();
    const previous = shiftYearMonth(month, -1);
    http.expectOne(`/api/spaces/1/payment-records?month=${previous}`).flush([]);
    await fixture.whenStable();
    expect(chip('Arriendo')?.textContent?.trim()).toBe('Pendiente');
    expect(row('Salario').querySelector('[data-testid="mark-paid"]')?.textContent).toContain('Marcar como recibido');
  });

  it('lays the calendar out as the real month, Monday first (critique M6)', () => {
    const [y, m] = month.split('-').map(Number);
    expect(el.querySelectorAll('.calendar .weekday')).toHaveLength(7);
    expect(el.querySelectorAll('.calendar .blank')).toHaveLength((new Date(y, m - 1, 1).getDay() + 6) % 7);
    expect(el.querySelectorAll('.calendar .day')).toHaveLength(new Date(y, m, 0).getDate());
  });

  it('marks a payment as paid through the dialog and reloads records and assets', async () => {
    const body: PayInput = { paidOn: `${month}-07`, amount: 200, period: month, fromAssetId: 1, note: null };
    dialogResult(body);
    row('Luz').querySelector<HTMLButtonElement>('[data-testid="mark-paid"]')!.click();
    expect(dialog.open.mock.calls[0][0]).toBe(PayDialog);
    expect(dialog.open.mock.calls[0][1].data).toMatchObject({ period: month, payment: { id: 6 } });
    expect(dialog.open.mock.calls[0][1].data.assets).toHaveLength(3);
    const post = http.expectOne({ method: 'POST', url: '/api/spaces/1/scheduled-payments/6/pay' });
    expect(post.request.body).toEqual(body);
    post.flush(record(106, 6, `${month}-07`, 200, 1), { status: 201, statusText: 'Created' });
    TestBed.tick();
    http.expectOne(`/api/spaces/1/payment-records?month=${month}`).flush([...RECORDS, record(106, 6, `${month}-07`, 200, 1)]);
    http.expectOne('/api/spaces/1/assets').flush(someAssets());
    await fixture.whenStable();
    expect(chip('Luz')?.textContent).toContain('✓ Pagado 07/');
    expect(notifications.success).toHaveBeenCalledWith('"Luz" marcado como pagado');
  });

  it('without ASSETS EDIT offers no asset to pay from and does not load them (security review #3, #4)', async () => {
    (TestBed.inject(PermissionsService) as unknown as TestPermissions).setLevels({ ASSETS: 'VIEW', PAYMENTS: 'EDIT' }, 'VIEWER');
    fixture.detectChanges();
    await fixture.whenStable();
    http.expectNone('/api/spaces/1/assets');
    dialogResult(undefined);
    fixture.componentInstance.markPaid(PAYMENTS[1]);
    expect(dialog.open.mock.calls[0][1].data.assets).toEqual([]);
  });

  it('does nothing when the pay dialog is cancelled', () => {
    dialogResult(undefined);
    row('Luz').querySelector<HTMLButtonElement>('[data-testid="mark-paid"]')!.click();
    http.expectNone({ method: 'POST' });
  });

  it('undoes a record only after confirmation', async () => {
    dialogResult(false);
    row('Arriendo').querySelector<HTMLButtonElement>('[data-testid="undo"]')!.click();
    expect(dialog.open.mock.calls[0][0]).toBe(ConfirmDialog);
    http.expectNone({ method: 'DELETE' });

    dialogResult(true);
    row('Arriendo').querySelector<HTMLButtonElement>('[data-testid="undo"]')!.click();
    http.expectOne({ method: 'DELETE', url: '/api/spaces/1/payment-records/103' }).flush(null, { status: 204, statusText: 'No Content' });
    TestBed.tick();
    http.expectOne(`/api/spaces/1/payment-records?month=${month}`).flush(RECORDS.slice(0, 1));
    http.expectOne('/api/spaces/1/assets').flush(someAssets());
    await fixture.whenStable();
    expect(chip('Arriendo')?.textContent?.trim()).toBe('Pendiente');
    expect(notifications.success).toHaveBeenCalledWith('Registro deshecho');
  });

  it('offers the CSV register as a link and downloads it through the API', () => {
    const link = el.querySelector<HTMLAnchorElement>('[data-testid="export-csv"]')!;
    expect(link.textContent).toContain('Descargar registro (CSV)');
    expect(link.getAttribute('href')).toBe('/api/spaces/1/payment-records/export.csv');

    const createObjectURL = vi.fn(() => 'blob:csv');
    const revokeObjectURL = vi.fn();
    Object.assign(URL, { createObjectURL, revokeObjectURL });
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => undefined);
    const event = new MouseEvent('click', { bubbles: true, cancelable: true });
    link.dispatchEvent(event);
    expect(event.defaultPrevented).toBe(true);
    http.expectOne('/api/spaces/1/payment-records/export.csv').flush('period,paid_on,name,type,amount,currency\n');
    expect(createObjectURL).toHaveBeenCalled();
    expect(click).toHaveBeenCalled();
    click.mockRestore();
  });
});
