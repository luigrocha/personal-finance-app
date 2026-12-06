import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { someAssets } from '../../../testing/fixtures';
import { ScheduledPayment } from '../../core/models';
import { PayDialog, PayDialogData } from './pay-dialog';

const rent: ScheduledPayment = { id: 3, name: 'Arriendo', dayOfMonth: 10, amount: 3200, currency: 'BRL', accountId: null, type: 'RENT' };

describe('PayDialog', () => {
  let fixture: ComponentFixture<PayDialog>;
  let el: HTMLElement;
  const close = vi.fn();

  function create(payment: ScheduledPayment) {
    close.mockReset();
    const data: PayDialogData = { payment, assets: someAssets(), period: '2026-12', today: new Date(2026, 11, 6) };
    TestBed.configureTestingModule({
      imports: [PayDialog],
      providers: [{ provide: MAT_DIALOG_DATA, useValue: data }, { provide: MatDialogRef, useValue: { close } }],
    });
    fixture = TestBed.createComponent(PayDialog);
    el = fixture.nativeElement;
    fixture.detectChanges();
  }

  it('defaults to today and the scheduled amount, and submits the pay body', () => {
    create(rent);
    expect(el.textContent).toContain('Marcar como pagado');
    expect(el.textContent).toContain('Descontar de');
    expect(el.querySelector<HTMLInputElement>('[data-testid="pay-date"]')!.value).toBe('2026-12-06');
    expect(el.querySelector<HTMLInputElement>('[data-testid="pay-amount"]')!.value).toBe('3200');

    const form = fixture.componentInstance.form;
    form.patchValue({ amount: 3199.999, fromAssetId: 1, note: '  transferencia  ' });
    el.querySelector<HTMLButtonElement>('[data-testid="pay-submit"]')!.click();
    expect(close).toHaveBeenCalledWith({ paidOn: '2026-12-06', amount: 3200, period: '2026-12', fromAssetId: 1, note: 'transferencia' });
  });

  it('sends null asset and note when left empty, and blocks invalid amounts', () => {
    create(rent);
    fixture.componentInstance.form.patchValue({ amount: 0 });
    fixture.componentInstance.save();
    expect(close).not.toHaveBeenCalled();
    fixture.componentInstance.form.patchValue({ amount: 100 });
    fixture.componentInstance.save();
    expect(close).toHaveBeenCalledWith(expect.objectContaining({ amount: 100, fromAssetId: null, note: null }));
  });

  it('uses "recibido" / "Sumar a" wording for income and hides debts', () => {
    create({ ...rent, type: 'INCOME', name: 'Salario' });
    expect(el.textContent).toContain('Marcar como recibido');
    expect(el.textContent).toContain('Sumar a');
    expect(el.textContent).not.toContain('Descontar de');
    expect(fixture.componentInstance.assets.map((a) => a.id)).toEqual([1, 2]);
  });
});
