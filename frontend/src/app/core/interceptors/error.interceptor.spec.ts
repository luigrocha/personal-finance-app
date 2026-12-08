import { HttpClient, HttpErrorResponse, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { NotificationService } from '../services/notification.service';
import { describeHttpError, errorInterceptor } from './error.interceptor';

describe('errorInterceptor', () => {
  const notifications = { error: vi.fn(), success: vi.fn() };

  beforeEach(() => {
    notifications.error.mockReset();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([errorInterceptor])),
        provideHttpClientTesting(),
        { provide: NotificationService, useValue: notifications },
      ],
    });
  });

  it('shows a Spanish message instead of the API detail and re-throws the error', () => {
    let caught: unknown;
    TestBed.inject(HttpClient)
      .get('/api/v1/x')
      .subscribe({ error: (e) => (caught = e) });
    TestBed.inject(HttpTestingController)
      .expectOne('/api/v1/x')
      .flush({ title: 'Bad Request', status: 400, detail: 'Mes inválido' }, { status: 400, statusText: 'Bad Request' });

    expect(notifications.error).toHaveBeenCalledWith('Algunos datos no son válidos. Revísalos e inténtalo de nuevo.');
    expect(caught).toBeInstanceOf(HttpErrorResponse);
  });

  it('does not notify on success', () => {
    TestBed.inject(HttpClient).get('/api/v1/ok').subscribe();
    TestBed.inject(HttpTestingController).expectOne('/api/v1/ok').flush({});
    expect(notifications.error).not.toHaveBeenCalled();
  });
});

describe('describeHttpError', () => {
  it('handles network errors', () => {
    expect(describeHttpError(new HttpErrorResponse({ status: 0 }))).toContain('No se pudo conectar');
  });

  it('maps the unsupported layout problem', () => {
    const error = new HttpErrorResponse({ status: 422, error: { title: 'Unsupported statement layout', status: 422 } });
    expect(describeHttpError(error)).toBe('Formato de extracto no soportado.');
  });

  it('explains the daily invitation caps and the rate limit in Spanish', () => {
    const cap = new HttpErrorResponse({ status: 429, error: { status: 429, detail: 'This space already sent 20 invitations', reason: 'SPACE_DAILY_LIMIT' } });
    expect(describeHttpError(cap)).toContain('límite de invitaciones');
    expect(describeHttpError(new HttpErrorResponse({ status: 429, error: { status: 429, detail: 'Rate limit exceeded' } }))).toContain('Demasiadas solicitudes');
  });

  it('falls back to a generic server message', () => {
    expect(describeHttpError(new HttpErrorResponse({ status: 503, error: 'down' }))).toContain('servidor');
  });

  it('never shows the API\'s English problem detail, says what to do instead', () => {
    const forbidden = new HttpErrorResponse({ status: 403, error: { status: 403, detail: 'Your role in this space does not allow this' } });
    expect(describeHttpError(forbidden)).toBe('Tu rol en este espacio no permite este cambio. Pide acceso a quien lo administra.');
    const missing = new HttpErrorResponse({ status: 404, error: { status: 404, detail: 'Mock: no handler for /x' } });
    expect(describeHttpError(missing)).not.toContain('Mock');
    expect(describeHttpError(new HttpErrorResponse({ status: 400, error: { status: 400, detail: 'name must not be blank' } }))).toContain('Revísalos');
  });

  it('gives each known conflict its own reason and next step', () => {
    const conflict = (detail: string) => describeHttpError(new HttpErrorResponse({ status: 409, error: { status: 409, detail } }));
    expect(conflict('A space needs at least one owner: make someone else owner first')).toContain('al menos un propietario');
    expect(conflict('This person is already a member of the space')).toBe('Esa persona ya es miembro del espacio.');
    expect(conflict('A statement due on 2026-01-10 was already imported for account 3')).toContain('ya se importó');
    expect(conflict('Something new')).toContain('Recarga');
  });
});
