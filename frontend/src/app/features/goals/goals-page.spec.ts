import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { of } from 'rxjs';
import { anOverview, someAssets } from '../../../testing/fixtures';
import { API_BASE_URL } from '../../core/config/api-base-url';
import { Goal } from '../../core/models';
import { NotificationService } from '../../core/services/notification.service';
import { toGoalInput } from './goal-dialog';
import { goalSourceLine, goalStatusLine, monthlyPlanBrl } from './goal-view';
import { GoalsPage } from './goals-page';
import { provideActiveSpace } from '../../../testing/space';

const EMERGENCY: Goal = {
  id: 1, name: 'Reserva', kind: 'EMERGENCY', currency: 'BRL', target: 18000, saved: 6000, remaining: 12000, progress: 0.3333,
  targetMonths: 3, targetDate: null, monthsLeft: null, monthlyNeeded: null, assetId: null, assetName: null,
  savedSource: 'LIQUID_ASSETS', monthlyExpenses: 6000,
};
const TRIP: Goal = {
  id: 2, name: 'Viaje', kind: 'SAVINGS', currency: 'USD', target: 1000, saved: 400, remaining: 600, progress: 0.4,
  targetMonths: null, targetDate: '2027-04-01', monthsLeft: 4, monthlyNeeded: 150, assetId: null, assetName: null,
  savedSource: 'MANUAL', monthlyExpenses: null,
};

describe('goal view helpers', () => {
  it('describes status and source', () => {
    expect(goalStatusLine(TRIP)).toMatch(/Faltan US\$\s?600,00 · US\$\s?150,00\/mes hasta abr/);
    expect(goalStatusLine(EMERGENCY)).toContain('Faltan R$ 12.000,00');
    expect(goalStatusLine({ ...TRIP, remaining: 0 })).toBe('Meta cumplida');
    expect(goalSourceLine(EMERGENCY)).toContain('liquidez alta');
    expect(goalSourceLine({ ...TRIP, savedSource: 'ASSET', assetName: 'CDB' })).toContain('"CDB"');
  });

  it('adds the monthly plan in BRL', () => {
    expect(monthlyPlanBrl([EMERGENCY, TRIP], 5)).toBe(750);
    expect(monthlyPlanBrl([TRIP], null)).toBe(0);
  });

  it('normalises the form into the API body', () => {
    expect(toGoalInput({ name: ' Fondo ', kind: 'EMERGENCY', currency: 'USD', targetAmount: 99, targetMonths: 3, targetDate: '', assetId: null, savedAmount: 10 }))
      .toEqual({ name: 'Fondo', kind: 'EMERGENCY', currency: 'BRL', targetAmount: null, targetMonths: 3, targetDate: null, assetId: null, savedAmount: null });
    expect(toGoalInput({ name: 'Viaje', kind: 'SAVINGS', currency: 'USD', targetAmount: 1000.456, targetMonths: 3, targetDate: '2027-04-01', assetId: null, savedAmount: null }))
      .toEqual({ name: 'Viaje', kind: 'SAVINGS', currency: 'USD', targetAmount: 1000.46, targetMonths: null, targetDate: '2027-04-01', assetId: null, savedAmount: 0 });
    expect(toGoalInput({ name: 'X', kind: 'SAVINGS', currency: 'BRL', targetAmount: 10, targetMonths: null, targetDate: '', assetId: 3, savedAmount: 5 }).savedAmount).toBeNull();
  });
});

describe('GoalsPage', () => {
  let fixture: ComponentFixture<GoalsPage>;
  let http: HttpTestingController;
  let el: HTMLElement;
  const notifications = { success: vi.fn(), error: vi.fn() };
  const dialog = { open: vi.fn() };
  const dialogResult = (value: unknown) => dialog.open.mockReturnValueOnce({ afterClosed: () => of(value) });

  beforeEach(async () => {
    notifications.success.mockReset();
    dialog.open.mockReset();
    TestBed.configureTestingModule({
      imports: [GoalsPage],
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
    fixture = TestBed.createComponent(GoalsPage);
    el = fixture.nativeElement;
    fixture.detectChanges();
    http.expectOne('/api/spaces/1/goals').flush([EMERGENCY, TRIP]);
    http.expectOne('/api/spaces/1/assets').flush(someAssets());
    http.expectOne('/api/spaces/1/dashboard/overview?months=3').flush(anOverview({ fxUsd: 5 }));
    await fixture.whenStable();
  });

  afterEach(() => http.verify());

  it('renders a card per goal with progress, status and the monthly plan', () => {
    const cards = el.querySelectorAll('[data-goal]');
    expect(cards).toHaveLength(2);
    expect(cards[0].textContent).toContain('3 meses × R$ 6.000,00');
    expect(cards[0].textContent).toContain('lo guardado en esta meta cubre 1,0 meses');
    expect(cards[0].querySelector('[data-testid="contribute"]')).toBeNull();
    expect(cards[1].querySelector('[role="progressbar"]')!.getAttribute('aria-valuenow')).toBe('40');
    expect(el.querySelector('[data-testid="goals-plan"]')!.textContent).toContain('R$ 750,00');
  });

  it('registers a contribution and reloads', async () => {
    dialogResult(100);
    (el.querySelector('[data-goal="2"] [data-testid="contribute"]') as HTMLButtonElement).click();
    const req = http.expectOne('/api/spaces/1/goals/2/contributions');
    expect(req.request.body).toEqual({ amount: 100 });
    req.flush({ ...TRIP, saved: 500 });
    TestBed.tick(); // lets the resource issue its reload request
    http.expectOne('/api/spaces/1/goals').flush([EMERGENCY, { ...TRIP, saved: 500 }]);
    await fixture.whenStable();
    expect(notifications.success).toHaveBeenCalledWith('Aporte registrado');
  });

  it('creates a goal from the dialog', async () => {
    dialogResult({ name: 'Auto', kind: 'SAVINGS', currency: 'BRL', targetAmount: 5000 });
    (el.querySelector('[data-testid="add-goal"]') as HTMLButtonElement).click();
    const req = http.expectOne('/api/spaces/1/goals');
    expect(req.request.method).toBe('POST');
    req.flush({ ...TRIP, id: 3, name: 'Auto' });
    TestBed.tick();
    http.expectOne('/api/spaces/1/goals').flush([EMERGENCY, TRIP]);
    await fixture.whenStable();
    expect(notifications.success).toHaveBeenCalledWith('Meta guardada');
  });
});
