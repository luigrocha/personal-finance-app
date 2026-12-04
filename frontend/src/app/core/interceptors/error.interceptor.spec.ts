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

  it('shows the problem detail and re-throws the error', () => {
    let caught: unknown;
    TestBed.inject(HttpClient)
      .get('/api/v1/x')
      .subscribe({ error: (e) => (caught = e) });
    TestBed.inject(HttpTestingController)
      .expectOne('/api/v1/x')
      .flush({ title: 'Bad Request', status: 400, detail: 'Mes inválido' }, { status: 400, statusText: 'Bad Request' });

    expect(notifications.error).toHaveBeenCalledWith('Mes inválido');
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

  it('falls back to a generic server message', () => {
    expect(describeHttpError(new HttpErrorResponse({ status: 503, error: 'down' }))).toContain('503');
  });
});
