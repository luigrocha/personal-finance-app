import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { ApplicationRef, Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { DEMO_HOOKS } from '../../../environments/demo-hooks.mock';
import { AuthService } from '../auth/auth.service';
import { API_BASE_URL } from '../config/api-base-url';
import { mockBackendInterceptor } from '../interceptors/mock-backend.interceptor';
import { MockBackend } from '../mocks/mock-backend';
import { PermissionsService } from '../permissions/permissions.service';
import { SpaceService } from '../services/space.service';
import { PersonaBanner } from './persona-banner';
import { DEMO_HOOKS_TOKEN, PersonaService } from './persona.service';
import { readPersona, storePersona } from './personas';

async function until(condition: () => boolean, timeoutMs = 3000): Promise<void> {
  const start = Date.now();
  while (!condition()) {
    if (Date.now() - start > timeoutMs) throw new Error('timed out');
    await new Promise((resolve) => setTimeout(resolve, 10));
  }
}

@Component({ template: '' })
class Blank {}

/** The real mock backend behind the interceptor: what the demo build does, minus the network latency waits. */
function setUp(hooks = DEMO_HOOKS) {
  TestBed.configureTestingModule({
    providers: [
      provideRouter([
        { path: '', component: Blank },
        { path: 'import', component: Blank },
        { path: 'payments', component: Blank },
      ]),
      provideHttpClient(withInterceptors([mockBackendInterceptor])),
      { provide: API_BASE_URL, useValue: '/api/v1' },
      { provide: DEMO_HOOKS_TOKEN, useValue: hooks },
    ],
  });
  TestBed.inject(MockBackend).reset(new Date(2026, 11, 15));
  return TestBed.inject(PersonaService);
}

describe('PersonaService', () => {
  beforeEach(() => {
    storePersona('owner');
    try {
      localStorage.removeItem('pf.space');
    } catch {
      /* no storage */
    }
  });
  afterEach(() => storePersona('owner'));

  it('views the demo as Bruno (viewer): his user, his only space, his permissions; remembered in the tab', async () => {
    const persona = setUp();
    expect(persona.available).toBe(true);
    expect(persona.impersonating()).toBe(false);

    await persona.switchTo('viewer');

    expect(persona.current().displayName).toBe('Bruno Ejemplo');
    expect(persona.impersonating()).toBe(true);
    expect(readPersona().key).toBe('viewer');
    expect(TestBed.inject(AuthService).user()).toMatchObject({ displayName: 'Bruno Ejemplo', email: 'bruno.ejemplo@example.com' });
    const spaces = TestBed.inject(SpaceService);
    expect(spaces.spaces().map((s) => s.name)).toEqual(['Casa (compartido)']);
    expect(spaces.activeId()).toBe(2);
    const permissions = TestBed.inject(PermissionsService);
    expect(permissions.role()).toBe('VIEWER');
    expect(permissions.canEdit('PAYMENTS')).toBe(true);
    expect(permissions.canView('IMPORT')).toBe(false);
    expect(permissions.canEdit('TRANSACTIONS')).toBe(false);

    await persona.switchTo('owner');
    expect(readPersona().key).toBe('owner');
    expect(spaces.spaces().map((s) => s.id)).toEqual([1, 2]);
    expect(permissions.role()).toBe('OWNER');
  });

  it('leaves a page the persona cannot open', async () => {
    const persona = setUp();
    const router = TestBed.inject(Router);
    await router.navigateByUrl('/import');
    await persona.switchTo('viewer');
    expect(router.url).toBe('/');

    await router.navigateByUrl('/payments');
    await persona.switchTo('editor');
    expect(router.url).toBe('/payments');
  });

  it('does nothing without mock hooks (real builds)', async () => {
    const persona = setUp(null as never);
    expect(persona.available).toBe(false);
    await persona.switchTo('viewer');
    expect(persona.impersonating()).toBe(false);
    expect(readPersona().key).toBe('owner');
  });
});

describe('PersonaBanner', () => {
  afterEach(() => storePersona('owner'));

  it('shows who the demo is seen as, in a live region, and goes back to the owner', async () => {
    const persona = setUp();
    const fixture = TestBed.createComponent(PersonaBanner);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('[role="status"]')).not.toBeNull();
    expect(el.querySelector('[data-testid="persona-banner"]')).toBeNull();

    await persona.switchTo('editor');
    TestBed.inject(ApplicationRef).tick();
    expect(el.querySelector('[role="status"]')?.textContent).toContain('Viendo como Ana Ejemplo (Editor)');
    const back = el.querySelector<HTMLButtonElement>('[data-testid="persona-reset"]')!;
    expect(back.textContent).toContain('Volver a Dueño');

    back.click();
    expect(persona.busy()).toBe(true);
    await until(() => !persona.busy());
    TestBed.inject(ApplicationRef).tick();
    expect(persona.current().key).toBe('owner');
    expect(el.querySelector('[data-testid="persona-banner"]')).toBeNull();
  });
});
