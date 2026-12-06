import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { API_BASE_URL } from '../../core/config/api-base-url';
import { RecurringCharge, RecurringReport } from '../../core/models';
import { normalizeDescription, isStable } from '../../core/mocks/recurring-detect';
import { RecurringPage, recurringLead } from './recurring-page';

const charge = (over: Partial<RecurringCharge>): RecurringCharge => ({
  key: 'X', name: 'X', category: 'SUBSCRIPTIONS', currency: 'BRL', months: 6, lastDate: '2026-12-06', amount: 10,
  previousAmount: 10, priceChange: null, missing: false, amountBase: 10, annualBase: 120,
  history: [{ month: '2026-11', amount: 10 }, { month: '2026-12', amount: 10 }], ...over,
});
const REPORT: RecurringReport = {
  from: '2026-07', to: '2026-12', currency: 'BRL', fxUsd: 5, monthlyTotal: 186.7, annualTotal: 2240.4, priceIncreases: 1,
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

  it('writes the lead sentence', () => {
    expect(recurringLead(186.7, 2240.4, 3, 1, 5)).toMatch(/^Pagas R\$ 186,70 al mes \(≈ US\$\s?37,34\) en 3 cobros que se repiten: R\$ 2\.240,40 al año\. 1 subieron de precio este mes\.$/);
  });
});

describe('RecurringPage', () => {
  let fixture: ComponentFixture<RecurringPage>;
  let http: HttpTestingController;
  let el: HTMLElement;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      imports: [RecurringPage],
      providers: [provideHttpClient(), provideHttpClientTesting(), { provide: API_BASE_URL, useValue: '/api' }],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(RecurringPage);
    el = fixture.nativeElement;
    fixture.detectChanges();
    http.expectOne('/api/recurring?months=6').flush(REPORT);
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
});
