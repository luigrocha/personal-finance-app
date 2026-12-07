import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { of } from 'rxjs';
import { aMonthSummary, someAssets } from '../../../testing/fixtures';
import { API_BASE_URL } from '../../core/config/api-base-url';
import { AssetInput } from '../../core/models';
import { NotificationService } from '../../core/services/notification.service';
import { currentYearMonth } from '../../shared/utils/format';
import { toAssetInput } from './asset-dialog';
import { PatrimonioPage } from './patrimonio-page';
import { provideActiveSpace } from '../../../testing/space';
import { TestPermissions } from '../../../testing/permissions';
import { PermissionsService } from '../../core/permissions/permissions.service';

describe('PatrimonioPage', () => {
  let fixture: ComponentFixture<PatrimonioPage>;
  let http: HttpTestingController;
  let el: HTMLElement;
  const notifications = { success: vi.fn(), error: vi.fn() };
  const dialog = { open: vi.fn() };
  const dialogResult = (value: unknown) => dialog.open.mockReturnValueOnce({ afterClosed: () => of(value) });

  beforeEach(async () => {
    notifications.success.mockReset();
    dialog.open.mockReset();
    TestBed.configureTestingModule({
      imports: [PatrimonioPage],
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
    fixture = TestBed.createComponent(PatrimonioPage);
    el = fixture.nativeElement;
    fixture.detectChanges();
    http.expectOne('/api/spaces/1/assets').flush(someAssets());
    http.expectOne(`/api/spaces/1/dashboard/month?month=${currentYearMonth()}`).flush(aMonthSummary({ fxUsd: 5 }));
    await fixture.whenStable();
  });

  afterEach(() => http.verify());

  const rows = () => Array.from(el.querySelectorAll<HTMLElement>('[data-testid="asset-row"]'));

  it('hides add, edit and delete without ASSETS edit', async () => {
    (TestBed.inject(PermissionsService) as unknown as TestPermissions).setRole('EDITOR'); // ASSETS = VIEW
    fixture.detectChanges();
    await fixture.whenStable();
    expect(el.querySelector('[data-testid="add-asset"]')).toBeNull();
    expect(rows()).toHaveLength(3);
    expect(el.querySelector('[data-testid="asset-row"] button')).toBeNull();
  });

  it('lists assets with BRL / USD conversions and Spanish liquidity labels', () => {
    expect(rows()).toHaveLength(3);
    const usdSavings = rows()[1].textContent ?? '';
    expect(usdSavings).toContain('Ahorro USD Demo');
    expect(usdSavings).toContain('Ahorro');
    expect(usdSavings).toContain('US$ 1.000,00');
    expect(usdSavings).toContain('R$ 5.000,00');
    expect(usdSavings).toContain('Alta');
  });

  it('shows debts in red', () => {
    const debt = rows()[2];
    expect(debt.classList).toContain('debt');
    expect(debt.textContent).toContain('-R$ 2.000,00');
    expect(debt.textContent).toContain('Deuda');
    expect(rows()[0].classList).not.toContain('debt');
  });

  it('shows net worth and liquid totals', () => {
    expect(el.querySelector('[data-testid="net-worth-row"]')?.textContent).toContain('R$ 23.000,00');
    expect(el.querySelector('[data-testid="net-worth-row"]')?.textContent).toContain('US$ 4.600,00');
    expect(el.querySelector('[data-testid="liquid-row"]')?.textContent).toContain('R$ 25.000,00');
    const kpis = Array.from(el.querySelectorAll('[data-testid="kpi-value"]')).map((k) => k.textContent?.trim());
    expect(kpis).toEqual(['R$ 23.000,00', 'R$ 25.000,00', '-R$ 2.000,00']);
  });

  it('creates an asset from the dialog and reloads', async () => {
    const input: AssetInput = { name: 'CDB Demo', type: 'CASH', currency: 'BRL', value: 1000, liquidity: 'HIGH' };
    dialogResult(input);
    el.querySelector<HTMLButtonElement>('[data-testid="add-asset"]')!.click();
    const post = http.expectOne({ method: 'POST', url: '/api/spaces/1/assets' });
    expect(post.request.body).toEqual(input);
    post.flush({ id: 9, ...input, updatedAt: '2026-12-06' });
    TestBed.tick(); // lets the resource issue its reload request
    http.expectOne('/api/spaces/1/assets').flush([...someAssets(), { id: 9, ...input, updatedAt: '2026-12-06' }]);
    await fixture.whenStable();
    expect(rows()).toHaveLength(4);
    expect(notifications.success).toHaveBeenCalledWith('Activo guardado');
  });

  it('edits an asset with PUT', () => {
    const input: AssetInput = { name: 'Reserva Demo', type: 'CASH', currency: 'BRL', value: 21000, liquidity: 'HIGH' };
    dialogResult(input);
    rows()[0].querySelector<HTMLButtonElement>('button[aria-label^="Editar"]')!.click();
    expect(dialog.open.mock.calls[0][1].data.asset.id).toBe(1);
    http.expectOne({ method: 'PUT', url: '/api/spaces/1/assets/1' }).flush({ id: 1, ...input, updatedAt: '2026-12-06' });
    TestBed.tick();
    http.expectOne('/api/spaces/1/assets').flush(someAssets());
  });

  it('deletes after confirmation and does nothing when cancelled', () => {
    dialogResult(false);
    rows()[2].querySelector<HTMLButtonElement>('button[aria-label^="Eliminar"]')!.click();
    http.expectNone({ method: 'DELETE', url: '/api/spaces/1/assets/3' });

    dialogResult(true);
    rows()[2].querySelector<HTMLButtonElement>('button[aria-label^="Eliminar"]')!.click();
    http.expectOne({ method: 'DELETE', url: '/api/spaces/1/assets/3' }).flush(null, { status: 204, statusText: 'No Content' });
    TestBed.tick();
    http.expectOne('/api/spaces/1/assets').flush(someAssets().slice(0, 2));
    expect(notifications.success).toHaveBeenCalledWith('Activo eliminado');
  });
});

describe('toAssetInput', () => {
  it('stores debts as negative with DEBT liquidity', () => {
    expect(toAssetInput({ name: ' Préstamo ', type: 'DEBT', currency: 'USD', value: 400.456, liquidity: 'HIGH' })).toEqual({
      name: 'Préstamo',
      type: 'DEBT',
      currency: 'USD',
      value: -400.46,
      liquidity: 'DEBT',
    });
  });

  it('keeps assets positive and never with DEBT liquidity', () => {
    const v = toAssetInput({ name: 'CDB', type: 'CASH', currency: 'BRL', value: -50, liquidity: 'DEBT' });
    expect(v.value).toBe(50);
    expect(v.liquidity).toBe('HIGH');
  });
});
