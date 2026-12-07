import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { API_BASE_URL } from '../../core/config/api-base-url';
import { RecurringCharge, RecurringReport } from '../../core/models';
import { normalizeDescription, isStable } from '../../core/mocks/recurring-detect';
import { MatDialog } from '@angular/material/dialog';
import { of } from 'rxjs';
import { NotificationService } from '../../core/services/notification.service';
import { RecurringPage, planSentence, recurringLead } from './recurring-page';
import { provideActiveSpace } from '../../../testing/space';

const charge = (over: Partial<RecurringCharge>): RecurringCharge => ({
  key: 'X', name: 'X', category: 'SUBSCRIPTIONS', currency: 'BRL', months: 6, lastDate: '2026-12-06', amount: 10,
  previousAmount: 10, priceChange: null, missing: false, amountBase: 10, annualBase: 120,
  history: [{ month: '2026-11', amount: 10 }, { month: '2026-12', amount: 10 }], decision: null, hint: null,
  plannedBase: over.amountBase ?? 10, ...over,
});
const REPORT: RecurringReport = {
  from: '2026-07', to: '2026-12', currency: 'BRL', fxUsd: 5, monthlyTotal: 186.7, annualTotal: 2240.4, priceIncreases: 1, plannedMonthly: 186.7, plannedSavings: 0, budgetLimit: 150,
  charges: [
    charge({ key: 'ACADEMIA', name: 'ACADEMIA EXEMPLO', amount: 119.9, amountBase: 119.9, annualBase: 1438.8 }),
    charge({ key: 'STREAMING', name: 'STREAMING FICTICIO', amount: 44.9, previousAmount: 39.9, priceChange: 0.1253, amountBase: 44.9, annualBase: 538.8 }),
    charge({ key: 'MUSICA', name: 'MUSICA EXEMPLO', amount: 21.9, amountBase: 21.9, annualBase: 262.8 }),
    charge({ key: 'NUVEM', name: 'NUVEM DEMO', amount: 9.9, amountBase: 9.9, missing: true }),
  ],
};

describe('recurring helpers', () => {
  it('normalizes like the API', () => {
    expect(normalizeDescription('NETFLIX.COM')).toBe('NETFLIX');
    expect(normalizeDescription('UBER *ONE MEMBERSHIP UBER')).toBe('UBER ONE');
    expect(normalizeDescription('PÃO DE AÇÚCAR 123')).toBe('PAO DE ACUCAR');
  });

  it('accepts amounts within 15% of the median', () => {
    expect(isStable([148.9, 128, 134.96])).toBe(true);
    expect(isStable([30, 250, 90])).toBe(false);
    expect(isStable([])).toBe(false);
  });

  it('writes the plan sentence only once something is decided', () => {
    expect(planSentence(REPORT)).toBeNull();
    const decided: RecurringReport = {
      ...REPORT,
      plannedMonthly: 141.8,
      plannedSavings: 44.9,
      charges: [{ ...REPORT.charges[1], decision: { decision: 'CANCEL', newAmount: null, note: null, decidedOn: '2026-12-07' }, plannedBase: 0 }],
    };
    expect(planSentence(decided)).toBe('Con tus decisiones pagarías R$ 141,80 al mes: ahorras R$ 44,90 (R$ 538,80 al año). Quedas dentro del tope de R$ 150,00.');
    expect(planSentence({ ...decided, budgetLimit: 100 })).toContain('Todavía te pasas del tope de R$ 100,00 por R$ 41,80.');
  });

  it('writes the lead sentence', () => {
    expect(recurringLead(186.7, 2240.4, 3, 1, 5)).toMatch(/^Pagas R\$ 186,70 al mes \(≈ US\$\s?37,34\) en 3 cobros que se repiten: R\$ 2\.240,40 al año\. 1 subieron de precio este mes\.$/);
  });
});

describe('RecurringPage', () => {
  const dialog = { open: vi.fn() };
  let fixture: ComponentFixture<RecurringPage>;
  let http: HttpTestingController;
  let el: HTMLElement;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      imports: [RecurringPage],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: API_BASE_URL, useValue: '/api' },
        provideActiveSpace(),
        { provide: NotificationService, useValue: { success: vi.fn(), error: vi.fn() } },
        { provide: MatDialog, useValue: dialog },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(RecurringPage);
    el = fixture.nativeElement;
    fixture.detectChanges();
    http.expectOne('/api/spaces/1/recurring?months=6').flush(REPORT);
    await fixture.whenStable();
  });

  afterEach(() => http.verify());

  it('lists charges with price increases and cancelled ones', () => {
    expect(el.querySelector('[data-testid="rec-lead"]')!.textContent).toContain('R$ 186,70 al mes');
    expect(el.querySelectorAll('[data-rec]')).toHaveLength(4);
    const up = el.querySelector('[data-rec="STREAMING"] [data-testid="badge-up"]')!;
    expect(up.textContent).toContain('Subió 12,5');
    expect(up.textContent).toContain('R$ 39,90 → R$ 44,90');
    expect(el.querySelector('[data-rec="NUVEM"]')!.classList).toContain('missing');
    expect(el.querySelector('[data-rec="NUVEM"] [data-testid="badge-missing"]')).not.toBeNull();
    expect(el.querySelector('[data-rec="ACADEMIA"]')!.textContent).toContain('R$ 1.438,80 al año');
  });

  it('asks to decide until something is decided', () => {
    expect(el.querySelector('[data-testid="rec-plan"]')).toBeNull();
    expect(el.textContent).toContain('Marca qué hacer con cada cobro');
    expect(el.querySelector('[data-rec="STREAMING"] [data-testid="decide"]')!.textContent).toContain('Decidir');
  });

  it('cancels a charge and reloads the report', async () => {
    fixture.componentInstance.decide(REPORT.charges[1], 'CANCEL');
    const req = http.expectOne('/api/spaces/1/recurring/decisions');
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual({ key: 'STREAMING', currency: 'BRL', decision: 'CANCEL', newAmount: null, note: null });
    req.flush({ decision: 'CANCEL', newAmount: null, note: null, decidedOn: '2026-12-07' });
    TestBed.tick();
    http.expectOne('/api/spaces/1/recurring?months=6').flush({
      ...REPORT,
      plannedMonthly: 141.8,
      plannedSavings: 44.9,
      charges: REPORT.charges.map((c) => (c.key === 'STREAMING' ? { ...c, decision: { decision: 'CANCEL', newAmount: null, note: null, decidedOn: '2026-12-07' }, plannedBase: 0 } : c)),
    });
    await fixture.whenStable();
    expect(el.querySelector('[data-testid="rec-plan"]')!.textContent).toContain('ahorras R$ 44,90');
    expect(el.querySelector('[data-rec="STREAMING"] [data-testid="decide"]')!.textContent).toContain('Cancelar');
  });

  it('downgrades with the price from the dialog', () => {
    dialog.open.mockReturnValueOnce({ afterClosed: () => of({ newAmount: 20.9, note: 'con anuncios' }) });
    fixture.componentInstance.downgrade(REPORT.charges[1]);
    const req = http.expectOne('/api/spaces/1/recurring/decisions');
    expect(req.request.body).toEqual({ key: 'STREAMING', currency: 'BRL', decision: 'DOWNGRADE', newAmount: 20.9, note: 'con anuncios' });
    req.flush({ decision: 'DOWNGRADE', newAmount: 20.9, note: 'con anuncios', decidedOn: '2026-12-07' });
    TestBed.tick();
    http.expectOne('/api/spaces/1/recurring?months=6').flush(REPORT);
  });
});
