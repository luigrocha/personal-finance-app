import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { anOverview } from '../../../testing/fixtures';
import { API_BASE_URL } from '../../core/config/api-base-url';
import { Trip } from '../../core/models';
import { NotificationService } from '../../core/services/notification.service';
import { defaultExpenseDate, tripSpentLine, tripStatusLine } from './trip-view';
import { TripsPage } from './trips-page';
import { provideActiveSpace } from '../../../testing/space';

const TRIP: Trip = {
  id: 9, name: 'Viaje demo', startDate: '2026-12-16', endDate: '2027-01-14', currency: 'USD', status: 'ONGOING', day: 6,
  totalDays: 30, expectedShare: 0.2, limit: 1200, spent: 240, remaining: 960, baseLimit: 6000, baseSpent: 1200,
  lines: [
    { id: 1, name: 'Comida', limit: 1000, spent: 150, remaining: 850, share: 0.15, overPace: false },
    { id: 2, name: 'Regalos', limit: 200, spent: 90, remaining: 110, share: 0.45, overPace: true },
  ],
};

describe('trip view helpers', () => {
  it('describes status, spending and the default date', () => {
    expect(tripStatusLine(TRIP)).toBe('Día 6 de 30 · a este ritmo deberías llevar 20% del tope');
    expect(tripStatusLine({ ...TRIP, status: 'UPCOMING', day: 0 })).toBe('Empieza el 16 dic · 30 días');
    expect(tripSpentLine(TRIP, 5)).toMatch(/^Llevas US\$\s?240,00 de US\$\s?1\.200,00 · quedan US\$\s?960,00 \(≈ R\$ 4\.800,00\)$/);
    expect(tripSpentLine({ ...TRIP, spent: 1300, remaining: -100 }, 5)).toContain('te pasaste por');
    expect(defaultExpenseDate(TRIP, '2026-12-10')).toBe('2026-12-16');
    expect(defaultExpenseDate(TRIP, '2026-12-20')).toBe('2026-12-20');
    expect(defaultExpenseDate(TRIP, '2027-02-01')).toBe('2027-01-14');
  });
});

describe('TripsPage', () => {
  let fixture: ComponentFixture<TripsPage>;
  let http: HttpTestingController;
  let el: HTMLElement;
  const notifications = { success: vi.fn(), error: vi.fn() };

  beforeEach(async () => {
    TestBed.configureTestingModule({
      imports: [TripsPage],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: API_BASE_URL, useValue: '/api' },
        provideActiveSpace(),
        { provide: NotificationService, useValue: notifications },
        { provide: MatDialog, useValue: { open: vi.fn() } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(TripsPage);
    el = fixture.nativeElement;
    fixture.detectChanges();
    http.expectOne('/api/spaces/1/trips').flush([TRIP]);
    http.expectOne('/api/spaces/1/dashboard/overview?months=3').flush(anOverview({ fxUsd: 5 }));
    // The expenses resource starts once the trip list arrives and a trip is selected.
    await new Promise((r) => setTimeout(r));
    TestBed.tick();
    http.expectOne('/api/spaces/1/trips/9/expenses').flush([{ id: 1, lineId: 2, lineName: 'Regalos', date: '2026-12-20', description: 'Recuerdos', amount: 90 }]);
    await fixture.whenStable();
  });

  afterEach(() => http.verify());

  it('shows the progress per line and flags the one over pace', () => {
    expect(el.querySelector('[data-testid="trip-spent"]')!.textContent).toContain('quedan');
    expect(el.querySelector('[data-line="Regalos"] [data-testid="over-pace"]')).not.toBeNull();
    expect(el.querySelector('[data-line="Comida"] [data-testid="over-pace"]')).toBeNull();
    expect(el.querySelectorAll('[data-expense]')).toHaveLength(1);
  });

  it('logs an expense and updates the trip', async () => {
    const page = fixture.componentInstance;
    page.expenseForm.setValue({ lineId: 1, amount: 35.5, description: ' Taxi ', date: '2026-12-21' });
    page.addExpense(TRIP);
    const req = http.expectOne('/api/spaces/1/trips/9/expenses');
    expect(req.request.body).toEqual({ lineId: 1, date: '2026-12-21', description: 'Taxi', amount: 35.5 });
    req.flush({ ...TRIP, spent: 275.5, remaining: 924.5 });
    TestBed.tick();
    http.expectOne('/api/spaces/1/trips/9/expenses').flush([]);
    await fixture.whenStable();
    expect(notifications.success).toHaveBeenCalledWith('Gasto anotado');
    expect(page.trip()!.spent).toBe(275.5);
  });

  it('moves a date outside the trip to the closest end', () => {
    const page = fixture.componentInstance;
    page.expenseForm.setValue({ lineId: 1, amount: 10, description: 'X', date: '2026-11-01' });
    page.addExpense(TRIP);
    const req = http.expectOne('/api/spaces/1/trips/9/expenses');
    expect(req.request.body.date).not.toBe('2026-11-01');
    req.flush(TRIP);
    TestBed.tick();
    http.expectOne('/api/spaces/1/trips/9/expenses').flush([]);
  });
});
