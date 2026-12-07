import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { API_BASE_URL } from '../config/api-base-url';
import { AccountsApi } from './accounts.api';
import { AssetsApi } from './assets.api';
import { BudgetsApi } from './budgets.api';
import { CategoryRulesApi } from './category-rules.api';
import { DashboardApi } from './dashboard.api';
import { PaymentRecordsApi } from './payment-records.api';
import { ScheduledPaymentsApi } from './scheduled-payments.api';
import { StatementsApi } from './statements.api';
import { TransactionsApi } from './transactions.api';
import { provideActiveSpace } from '../../../testing/space';

const BASE = 'http://api.test/api/v1';

describe('API services', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), { provide: API_BASE_URL, useValue: BASE }, provideActiveSpace()],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  describe('AccountsApi', () => {
    it('GET /me and /accounts', () => {
      const api = TestBed.inject(AccountsApi);
      api.me().subscribe((me) => expect(me.name).toBe('Demo User'));
      http.expectOne(`${BASE}/me`).flush({ id: 1, name: 'Demo User', baseCurrency: 'BRL' });

      api.list().subscribe((list) => expect(list).toHaveLength(0));
      const req = http.expectOne(`${BASE}/spaces/1/accounts`);
      expect(req.request.method).toBe('GET');
      req.flush([]);
    });
  });

  describe('DashboardApi', () => {
    it('requests the month summary with the month query param', () => {
      TestBed.inject(DashboardApi).month('2026-12').subscribe();
      const req = http.expectOne((r) => r.url === `${BASE}/spaces/1/dashboard/month`);
      expect(req.request.params.get('month')).toBe('2026-12');
      req.flush({});
    });

    it('requests the trend with months=12 by default', () => {
      TestBed.inject(DashboardApi).trend().subscribe();
      const req = http.expectOne((r) => r.url === `${BASE}/spaces/1/dashboard/trend`);
      expect(req.request.params.get('months')).toBe('12');
      req.flush([]);
    });
  });

  describe('DashboardApi.overview', () => {
    it('requests the overview with months=4 by default or the given months', () => {
      const api = TestBed.inject(DashboardApi);
      api.overview().subscribe();
      http.expectOne(`${BASE}/spaces/1/dashboard/overview?months=4`).flush({});
      api.overview(12).subscribe((o) => expect(o.fxUsd).toBe(5.05));
      const req = http.expectOne((r) => r.url === `${BASE}/spaces/1/dashboard/overview`);
      expect(req.request.params.get('months')).toBe('12');
      req.flush({ fxUsd: 5.05 });
    });
  });

  describe('AssetsApi', () => {
    it('supports CRUD on /assets', () => {
      const api = TestBed.inject(AssetsApi);
      const input = { name: 'Préstamo', type: 'DEBT' as const, currency: 'USD' as const, value: -400, liquidity: 'DEBT' as const };
      api.list().subscribe((list) => expect(list).toHaveLength(1));
      http.expectOne({ method: 'GET', url: `${BASE}/spaces/1/assets` }).flush([{ id: 1, ...input, updatedAt: '2026-12-01' }]);
      api.create(input).subscribe((a) => expect(a.id).toBe(2));
      const post = http.expectOne({ method: 'POST', url: `${BASE}/spaces/1/assets` });
      expect(post.request.body).toEqual(input);
      post.flush({ id: 2, ...input, updatedAt: '2026-12-06' }, { status: 201, statusText: 'Created' });
      api.update(2, { ...input, value: -300 }).subscribe();
      const put = http.expectOne({ method: 'PUT', url: `${BASE}/spaces/1/assets/2` });
      expect(put.request.body.value).toBe(-300);
      put.flush({ id: 2, ...input, value: -300, updatedAt: '2026-12-06' });
      api.delete(2).subscribe();
      http.expectOne({ method: 'DELETE', url: `${BASE}/spaces/1/assets/2` }).flush(null, { status: 204, statusText: 'No Content' });
    });
  });

  describe('TransactionsApi', () => {
    it('sends only non-empty filters as query params', () => {
      TestBed.inject(TransactionsApi)
        .list({ from: '2026-12-01', to: null, accountId: 3, category: undefined })
        .subscribe();
      const req = http.expectOne((r) => r.url === `${BASE}/spaces/1/transactions`);
      expect(req.request.params.keys().sort()).toEqual(['accountId', 'from']);
      expect(req.request.params.get('accountId')).toBe('3');
      req.flush([]);
    });

    it('PATCHes the category', () => {
      TestBed.inject(TransactionsApi).updateCategory(100, 'GROCERIES').subscribe((tx) => expect(tx.category).toBe('GROCERIES'));
      const req = http.expectOne(`${BASE}/spaces/1/transactions/100`);
      expect(req.request.method).toBe('PATCH');
      expect(req.request.body).toEqual({ category: 'GROCERIES' });
      req.flush({ id: 100, category: 'GROCERIES' });
    });
  });

  describe('StatementsApi', () => {
    it('uploads the PDF as multipart form data', () => {
      const file = new File(['%PDF-1.4'], 'fatura.pdf', { type: 'application/pdf' });
      TestBed.inject(StatementsApi).import(file, 'SANTANDER', 1).subscribe();
      const req = http.expectOne(`${BASE}/spaces/1/statements/import`);
      expect(req.request.method).toBe('POST');
      const body = req.request.body as FormData;
      expect(body.get('institution')).toBe('SANTANDER');
      expect(body.get('accountId')).toBe('1');
      expect((body.get('file') as File).name).toBe('fatura.pdf');
      req.flush({ id: 10 }, { status: 201, statusText: 'Created' });
    });

    it('filters statements by account', () => {
      TestBed.inject(StatementsApi).list(2).subscribe();
      http.expectOne(`${BASE}/spaces/1/statements?accountId=2`).flush([]);
      TestBed.inject(StatementsApi).list().subscribe();
      http.expectOne(`${BASE}/spaces/1/statements`).flush([]);
    });
  });

  describe('BudgetsApi', () => {
    it('PUTs the monthly limit by category', () => {
      TestBed.inject(BudgetsApi).upsert('ONLINE_SHOPPING', 300).subscribe();
      const req = http.expectOne(`${BASE}/spaces/1/budgets/ONLINE_SHOPPING`);
      expect(req.request.method).toBe('PUT');
      expect(req.request.body).toEqual({ monthlyLimit: 300 });
      req.flush({});
    });
  });

  describe('CategoryRulesApi', () => {
    it('lists and creates rules', () => {
      const api = TestBed.inject(CategoryRulesApi);
      api.list().subscribe();
      http.expectOne(`${BASE}/spaces/1/category-rules`).flush([]);
      api.create({ pattern: 'ACME', category: 'ONLINE_SHOPPING', priority: 10 }).subscribe();
      const req = http.expectOne(`${BASE}/spaces/1/category-rules`);
      expect(req.request.method).toBe('POST');
      expect(req.request.body).toEqual({ pattern: 'ACME', category: 'ONLINE_SHOPPING', priority: 10 });
      req.flush({ id: 1 });
    });
  });

  describe('ScheduledPaymentsApi', () => {
    it('supports CRUD', () => {
      const api = TestBed.inject(ScheduledPaymentsApi);
      const input = { name: 'Luz', dayOfMonth: 18, amount: 200, currency: 'BRL' as const, accountId: null, type: 'UTILITY' as const };
      api.list().subscribe();
      http.expectOne({ method: 'GET', url: `${BASE}/spaces/1/scheduled-payments` }).flush([]);
      api.create(input).subscribe();
      http.expectOne({ method: 'POST', url: `${BASE}/spaces/1/scheduled-payments` }).flush({ id: 9, ...input });
      api.update(9, input).subscribe();
      http.expectOne({ method: 'PUT', url: `${BASE}/spaces/1/scheduled-payments/9` }).flush({ id: 9, ...input });
      api.delete(9).subscribe();
      http.expectOne({ method: 'DELETE', url: `${BASE}/spaces/1/scheduled-payments/9` }).flush(null);
    });
  });

  describe('PaymentRecordsApi (v1.2)', () => {
    const record = { id: 7, scheduledPaymentId: 3, name: 'Rent', period: '2026-12', paidOn: '2026-12-06', amount: 2300, currency: 'BRL' as const, fromAssetId: 1, note: null };

    it('lists the records of a month, or lets the backend default it', () => {
      const api = TestBed.inject(PaymentRecordsApi);
      api.list('2026-12').subscribe((list) => expect(list[0].paidOn).toBe('2026-12-06'));
      const req = http.expectOne((r) => r.url === `${BASE}/spaces/1/payment-records`);
      expect(req.request.method).toBe('GET');
      expect(req.request.params.get('month')).toBe('2026-12');
      req.flush([record]);
      api.list().subscribe();
      http.expectOne(`${BASE}/spaces/1/payment-records`).flush([]);
    });

    it('POSTs /scheduled-payments/{id}/pay with the body (empty by default)', () => {
      const api = TestBed.inject(PaymentRecordsApi);
      const body = { paidOn: '2026-12-06', amount: 2300, period: '2026-12', fromAssetId: 1, note: 'ok' };
      api.pay(3, body).subscribe((r) => expect(r.id).toBe(7));
      const post = http.expectOne({ method: 'POST', url: `${BASE}/spaces/1/scheduled-payments/3/pay` });
      expect(post.request.body).toEqual(body);
      post.flush(record, { status: 201, statusText: 'Created' });
      api.pay(4).subscribe();
      expect(http.expectOne({ method: 'POST', url: `${BASE}/spaces/1/scheduled-payments/4/pay` }).request.body).toEqual({});
    });

    it('DELETEs a record and downloads the CSV as text', () => {
      const api = TestBed.inject(PaymentRecordsApi);
      api.delete(7).subscribe();
      http.expectOne({ method: 'DELETE', url: `${BASE}/spaces/1/payment-records/7` }).flush(null, { status: 204, statusText: 'No Content' });
      expect(api.exportUrl()).toBe(`${BASE}/spaces/1/payment-records/export.csv`);
      api.exportCsv().subscribe((csv) => expect(csv.startsWith('period,paid_on')).toBe(true));
      const req = http.expectOne(`${BASE}/spaces/1/payment-records/export.csv`);
      expect(req.request.responseType).toBe('text');
      req.flush('period,paid_on,name,type,amount,currency\n');
    });
  });
});
