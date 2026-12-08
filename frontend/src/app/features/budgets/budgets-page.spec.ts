import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { aMonthSummary } from '../../../testing/fixtures';
import { API_BASE_URL } from '../../core/config/api-base-url';
import { Budget, CATEGORIES } from '../../core/models';
import { NotificationService } from '../../core/services/notification.service';
import { currentYearMonth } from '../../shared/utils/format';
import { BudgetsPage } from './budgets-page';
import { provideActiveSpace } from '../../../testing/space';

describe('BudgetsPage', () => {
  let fixture: ComponentFixture<BudgetsPage>;
  let http: HttpTestingController;
  let el: HTMLElement;
  const notifications = { success: vi.fn(), error: vi.fn() };
  const budgets: Budget[] = [
    { id: 1, category: 'ONLINE_SHOPPING', monthlyLimit: 300, currency: 'BRL' },
    { id: 2, category: 'GROCERIES', monthlyLimit: 1000, currency: 'BRL' },
  ];

  beforeEach(async () => {
    notifications.success.mockReset();
    TestBed.configureTestingModule({
      imports: [BudgetsPage],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: API_BASE_URL, useValue: '/api' },
        provideActiveSpace(),
        { provide: NotificationService, useValue: notifications },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(BudgetsPage);
    el = fixture.nativeElement;
    // Pending requests keep the app "unstable", so render synchronously and flush first.
    fixture.detectChanges();
    flushLoad();
    await fixture.whenStable();
  });

  afterEach(() => http.verify());

  function flushLoad() {
    http.expectOne('/api/spaces/1/budgets').flush(budgets);
    http.expectOne(`/api/spaces/1/dashboard/month?month=${currentYearMonth()}`).flush(aMonthSummary());
  }

  const input = (category: string) =>
    el.querySelector<HTMLInputElement>(`[data-category="${category}"] input`)!;
  const saveButton = () => el.querySelector<HTMLButtonElement>('[data-testid="save-budgets"]')!;

  it('shows one row per category with budgeted ones first', () => {
    const rows = el.querySelectorAll<HTMLElement>('[data-testid="budget-row"]');
    expect(rows).toHaveLength(CATEGORIES.length);
    expect(rows[0].dataset['category']).toBe('ONLINE_SHOPPING');
    expect(rows[0].textContent).toContain('R$ 600,00'); // current spent
    expect(rows[0].querySelector('app-progress-bar')).not.toBeNull();
    expect(input('ONLINE_SHOPPING').value).toBe('300');
    expect(input('TRAVEL').value).toBe('');
  });

  it('folds categories with no cap and no spending behind one button (critique F12)', () => {
    const folded = el.querySelectorAll('[data-testid="budget-row"].folded');
    expect(folded.length).toBeGreaterThan(0);
    expect(el.querySelector('[data-category="ONLINE_SHOPPING"]')!.classList).not.toContain('folded');
    el.querySelector<HTMLButtonElement>('[data-testid="show-idle"]')!.click();
    fixture.detectChanges();
    expect(el.querySelectorAll('[data-testid="budget-row"].folded')).toHaveLength(0);
  });

  it('disables save until something changes', () => {
    expect(saveButton().disabled).toBe(true);
  });

  it('PUTs only the edited caps and reloads', async () => {
    const travel = input('TRAVEL');
    travel.value = '800';
    travel.dispatchEvent(new Event('input'));
    const online = input('ONLINE_SHOPPING');
    online.value = '350';
    online.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    await fixture.whenStable();

    expect(saveButton().disabled).toBe(false);
    expect(saveButton().textContent).toContain('(2)');
    saveButton().click();

    const puts = http.match((r) => r.method === 'PUT');
    expect(puts.map((r) => [r.request.url, r.request.body])).toEqual([
      ['/api/spaces/1/budgets/ONLINE_SHOPPING', { monthlyLimit: 350 }],
      ['/api/spaces/1/budgets/TRAVEL', { monthlyLimit: 800 }],
    ]);
    puts.forEach((r) => r.flush({}));
    TestBed.tick(); // lets both resources issue their reload requests

    expect(notifications.success).toHaveBeenCalled();
    flushLoad();
    await fixture.whenStable();
  });

  it('does not save invalid (negative) caps', async () => {
    const travel = input('TRAVEL');
    travel.value = '-5';
    travel.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.componentInstance.save();
    expect(http.match((r) => r.method === 'PUT')).toHaveLength(0);
  });
});
