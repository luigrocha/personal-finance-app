import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { API_BASE_URL } from '../config/api-base-url';
import { AccountsApi } from './accounts.api';
import { AssetsApi } from './assets.api';
import { BudgetsApi } from './budgets.api';
import { CategoryRulesApi } from './category-rules.api';
import { DashboardApi } from './dashboard.api';
import { ScheduledPaymentsApi } from './scheduled-payments.api';
import { StatementsApi } from './statements.api';
import { TransactionsApi } from './transactions.api';

const BASE = 'http://api.test/api/v1';

describe('API services', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), { provide: API_BASE_URL, useValue: BASE }],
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
      const req = http.expectOne(`${BASE}/accounts`);
      expect(req.request.method).toBe('GET');
      req.flush([]);
    });
  });

  describe('DashboardApi', () => {
    it('requests the month summary with the month query param', () => {
      TestBed.inject(DashboardApi).month('2026-12').subscribe();
      const req = http.expectOne((r) => r.url === `${BASE}/dashboard/month`);
      expect(req.request.params.get('month')).toBe('2026-12');
      req.flush({});
    });

    it('requests the trend with months=12 by default', () => {
      TestBed.inject(DashboardApi).trend().subscribe();
      const req = http.expectOne((r) => r.url === `${BASE}/dashboard/trend`);
      expect(req.request.params.get('months')).toBe('12');
      req.flush([]);
    });
  });

  describe('DashboardApi.overview', () => {
    it('requests the overview with months=4 by default or the given months', () => {
      const api = TestBed.inject(DashboardApi);
      api.overview().subscribe();
      http.expectOne(`${BASE}/dashboard/overview?months=4`).flush({});
      api.overview(12).subscribe((o) => expect(o.fxUsd).toBe(5.05));
      const req = http.expectOne((r) => r.url === `${BASE}/dashboard/overview`);
      expect(req.request.params.get('months')).toBe('12');
      req.flush({ fxUsd: 5.05 });
    });
  });

  describe('AssetsApi', () => {
    it('supports CRUD on /assets', () => {
      const api = TestBed.inject(AssetsApi);
      const input = { name: 'Préstamo', type: 'DEBT' as const, currency: 'USD' as const, value: -400, liquidity: 'DEBT' as const };
      api.list().subscribe((list) => expect(list).toHaveLength(1));
      http.expectOne({ method: 'GET', url: `${BASE}/assets` }).flush([{ id: 1, ...input, updatedAt: '2026-12-01' }]);
      api.create(input).subscribe((a) => expect(a.id).toBe(2));
      const post = http.expectOne({ method: 'POST', url: `${BASE}/assets` });
      expect(post.request.body).toEqual(input);
      post.flush({ id: 2, ...input, updatedAt: '2026-12-06' }, { status: 201, statusText: 'Created' });
      api.update(2, { ...input, value: -300 }).subscribe();
      const put = http.expectOne({ method: 'PUT', url: `${BASE}/assets/2` });
      expect(put.request.body.value).toBe(-300);
      put.flush({ id: 2, ...input, value: -300, updatedAt: '2026-12-06' });
      api.delete(2).subscribe();
      http.expectOne({ method: 'DELETE', url: `${BASE}/assets/2` }).flush(null, { status: 204, statusText: 'No Content' });
    });
  });

  describe('TransactionsApi', () => {
    it('sends only non-empty filters as query params', () => {
      TestBed.inject(TransactionsApi)
        .list({ from: '2026-12-01', to: null, accountId: 3, category: undefined })
        .subscribe();
      const req = http.expectOne((r) => r.url === `${BASE}/transactions`);
      expect(req.request.params.keys().sort()).toEqual(['accountId', 'from']);
      expect(req.request.params.get('accountId')).toBe('3');
      req.flush([]);
    });

    it('PATCHes the category', () => {
      TestBed.inject(TransactionsApi).updateCategory(100, 'GROCERIES').subscribe((tx) => expect(tx.category).toBe('GROCERIES'));
      const req = http.expectOne(`${BASE}/transactions/100`);
      expect(req.request.method).toBe('PATCH');
      expect(req.request.body).toEqual({ category: 'GROCERIES' });
      req.flush({ id: 100, category: 'GROCERIES' });
    });
  });

  describe('StatementsApi', () => {
    it('uploads the PDF as multipart form data', () => {
      const file = new File(['%PDF-1.4'], 'fatura.pdf', { type: 'application/pdf' });
      TestBed.inject(StatementsApi).import(file, 'SANTANDER', 1).subscribe();
      const req = http.expectOne(`${BASE}/statements/import`);
      expect(req.request.method).toBe('POST');
      const body = req.request.body as FormData;
      expect(body.get('institution')).toBe('SANTANDER');
      expect(body.get('accountId')).toBe('1');
      expect((body.get('file') as File).name).toBe('fatura.pdf');
      req.flush({ id: 10 }, { status: 201, statusText: 'Created' });
    });

    it('filters statements by account', () => {
      TestBed.inject(StatementsApi).list(2).subscribe();
      http.expectOne(`${BASE}/statements?accountId=2`).flush([]);
      TestBed.inject(StatementsApi).list().subscribe();
      http.expectOne(`${BASE}/statements`).flush([]);
    });
  });

  describe('BudgetsApi', () => {
    it('PUTs the monthly limit by category', () => {
      TestBed.inject(BudgetsApi).upsert('ONLINE_SHOPPING', 300).subscribe();
      const req = http.expectOne(`${BASE}/budgets/ONLINE_SHOPPING`);
      expect(req.request.method).toBe('PUT');
      expect(req.request.body).toEqual({ monthlyLimit: 300 });
      req.flush({});
    });
  });

  describe('CategoryRulesApi', () => {
    it('lists and creates rules', () => {
      const api = TestBed.inject(CategoryRulesApi);
      api.list().subscribe();
      http.expectOne(`${BASE}/category-rules`).flush([]);
      api.create({ pattern: 'ACME', category: 'ONLINE_SHOPPING', priority: 10 }).subscribe();
      const req = http.expectOne(`${BASE}/category-rules`);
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
      http.expectOne({ method: 'GET', url: `${BASE}/scheduled-payments` }).flush([]);
      api.create(input).subscribe();
      http.expectOne({ method: 'POST', url: `${BASE}/scheduled-payments` }).flush({ id: 9, ...input });
      api.update(9, input).subscribe();
      http.expectOne({ method: 'PUT', url: `${BASE}/scheduled-payments/9` }).flush({ id: 9, ...input });
      api.delete(9).subscribe();
      http.expectOne({ method: 'DELETE', url: `${BASE}/scheduled-payments/9` }).flush(null);
    });
  });
});
