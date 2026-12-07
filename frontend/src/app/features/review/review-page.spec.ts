import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { API_BASE_URL } from '../../core/config/api-base-url';
import { Transaction } from '../../core/models';
import { NotificationService } from '../../core/services/notification.service';
import { ReviewPage } from './review-page';
import { provideActiveSpace } from '../../../testing/space';

const tx = (id: number, description: string, amount: number, date = '2026-12-04'): Transaction => ({
  id, accountId: 1, statementId: 10, date, description, amount, currency: 'BRL', category: 'OTHER',
  installment: null, kind: 'PURCHASE', reviewed: false,
});
const PENDING = [tx(1, 'MERCADO DEMO', 100), tx(2, 'LOJA TESTE', 50.5), tx(3, 'MERCADO DEMO', 20, '2026-12-02')];

describe('ReviewPage', () => {
  let fixture: ComponentFixture<ReviewPage>;
  let http: HttpTestingController;
  let el: HTMLElement;
  const notifications = { success: vi.fn(), error: vi.fn() };

  beforeEach(async () => {
    notifications.success.mockReset();
    TestBed.configureTestingModule({
      imports: [ReviewPage],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: API_BASE_URL, useValue: '/api' },
        provideActiveSpace(),
        { provide: NotificationService, useValue: notifications },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(ReviewPage);
    el = fixture.nativeElement;
    fixture.detectChanges();
    http.expectOne('/api/spaces/1/transactions?reviewed=false').flush(PENDING);
    await fixture.whenStable();
  });

  afterEach(() => http.verify());

  const rows = () => el.querySelectorAll('[data-tx]');

  it('lists pending movements with their total', () => {
    expect(rows()).toHaveLength(3);
    expect(el.querySelector('[data-testid="review-total"]')!.textContent).toContain('3 movimientos · R$ 170,50');
  });

  it('confirms one movement and removes it from the inbox', async () => {
    (rows()[1].querySelector('[data-testid="confirm-one"]') as HTMLButtonElement).click();
    const req = http.expectOne('/api/spaces/1/transactions/review');
    expect(req.request.body).toEqual({ ids: [2], category: null, createRule: false });
    req.flush([{ ...PENDING[1], reviewed: true }]);
    await fixture.whenStable();
    expect(rows()).toHaveLength(2);
    expect(notifications.success).toHaveBeenCalledWith('1 confirmados');
  });

  it('confirms the selection with a new category and learns a rule', async () => {
    const page = fixture.componentInstance;
    page.toggleAll(true);
    page.bulkCategory = 'GROCERIES';
    page.learn = true;
    page.confirmSelected();
    const req = http.expectOne('/api/spaces/1/transactions/review');
    expect(req.request.body).toEqual({ ids: [1, 2, 3], category: 'GROCERIES', createRule: true });
    req.flush(PENDING.map((t) => ({ ...t, category: 'GROCERIES', reviewed: true })));
    await fixture.whenStable();
    expect(el.querySelector('[data-testid="review-empty"]')).not.toBeNull();
    expect(notifications.success).toHaveBeenCalledWith('3 confirmados y regla guardada');
    expect(page.selected().size).toBe(0);
  });

  it('changing a row category confirms it and creates a rule', () => {
    fixture.componentInstance.recategorize(PENDING[0], 'DINING_OUT');
    const req = http.expectOne('/api/spaces/1/transactions/review');
    expect(req.request.body).toEqual({ ids: [1], category: 'DINING_OUT', createRule: true });
    req.flush([{ ...PENDING[0], category: 'DINING_OUT', reviewed: true }]);
  });
});
