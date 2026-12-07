import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { API_BASE_URL } from '../../core/config/api-base-url';
import { InvitationPreview } from '../../core/models';
import { NotificationService } from '../../core/services/notification.service';
import { SpaceService } from '../../core/services/space.service';
import { InvitationPage } from './invitation-page';

const PREVIEW: InvitationPreview = {
  spaceName: 'Casa (test)', invitedBy: 'Ana Ejemplo', role: 'EDITOR', email: 'c***@example.com', expiresAt: '2030-01-08T10:00:00Z', status: 'PENDING',
};

describe('InvitationPage', () => {
  let fixture: ComponentFixture<InvitationPage>;
  let http: HttpTestingController;
  let el: HTMLElement;
  const notifications = { success: vi.fn(), error: vi.fn() };
  const auth = { user: () => ({ email: 'otra@example.com' }), logout: vi.fn().mockResolvedValue(undefined) };
  const spaces = { load: vi.fn(() => of([])), select: vi.fn() };

  function render(answer: (req: ReturnType<HttpTestingController['expectOne']>) => void) {
    TestBed.configureTestingModule({
      imports: [InvitationPage],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: API_BASE_URL, useValue: '/api' },
        { provide: NotificationService, useValue: notifications },
        { provide: AuthService, useValue: auth },
        { provide: SpaceService, useValue: spaces },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(InvitationPage);
    el = fixture.nativeElement;
    fixture.detectChanges();
    const preview = http.expectOne({ method: 'POST', url: '/api/invitations/preview' });
    expect(preview.request.body).toEqual({ token: 'tok-123' }); // never in the URL (security review 2, N6)
    answer(preview);
    fixture.detectChanges();
  }

  const problem = (status: number, extra: object = {}) => [{ type: 'about:blank', status, ...extra }, { status, statusText: 'x' }] as const;

  beforeEach(() => sessionStorage.setItem('pf.invitationToken', 'tok-123'));

  afterEach(() => {
    http.verify();
    vi.clearAllMocks();
    sessionStorage.clear();
  });

  it('shows who invites to which space and role', () => {
    render((r) => r.flush(PREVIEW));
    expect(el.querySelector('[data-testid="invitation-headline"]')!.textContent).toContain('Ana Ejemplo te invita a «Casa (test)» como Editor');
    expect(el.textContent).toContain('c***@example.com');
    expect(el.textContent).toContain('08/01/2030');
  });

  it('accepts, reloads the spaces, selects the new one and goes home', async () => {
    render((r) => r.flush(PREVIEW));
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    el.querySelector<HTMLButtonElement>('[data-testid="invitation-accept"]')!.click();
    const accept = http.expectOne({ method: 'POST', url: '/api/invitations/accept' });
    expect(accept.request.body).toEqual({ token: 'tok-123' });
    accept.flush({ id: 9, name: 'Casa (test)', personal: false, baseCurrency: 'BRL', role: 'EDITOR' });
    expect(spaces.load).toHaveBeenCalled();
    expect(spaces.select).toHaveBeenCalledWith(9);
    expect(navigate).toHaveBeenCalledWith('/');
    expect(sessionStorage.getItem('pf.invitationToken')).toBeNull();
  });

  it('declining stores nothing and goes home', () => {
    render((r) => r.flush(PREVIEW));
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    el.querySelector<HTMLButtonElement>('[data-testid="invitation-decline"]')!.click();
    expect(navigate).toHaveBeenCalledWith('/');
    expect(sessionStorage.getItem('pf.invitationToken')).toBeNull();
  });

  it('explains an expired link', () => {
    render((r) => r.flush(...problem(410, { reason: 'EXPIRED' })));
    expect(el.querySelector('[data-testid="invitation-expired"]')!.textContent).toContain('Esta invitación expiró');
    expect(notifications.error).not.toHaveBeenCalled();
  });

  it('explains a used link and an unknown one', () => {
    render((r) => r.flush(...problem(410, { reason: 'ACCEPTED' })));
    expect(el.querySelector('[data-testid="invitation-used"]')).not.toBeNull();
  });

  it('explains a link whose inviter can no longer grant it', () => {
    render((r) => r.flush(...problem(410, { reason: 'INVITER_NO_LONGER_ALLOWED' })));
    expect(el.querySelector('[data-testid="invitation-withdrawn"]')!.textContent).toContain('ya no es válida');
  });

  it('without a link in this tab shows "not found" and asks nothing', () => {
    sessionStorage.clear();
    TestBed.configureTestingModule({
      imports: [InvitationPage],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: API_BASE_URL, useValue: '/api' },
        { provide: AuthService, useValue: auth },
        { provide: SpaceService, useValue: spaces },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(InvitationPage);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[data-testid="invitation-not-found"]')).not.toBeNull();
  });

  it('explains an unknown or revoked link', () => {
    render((r) => r.flush(...problem(404)));
    expect(el.querySelector('[data-testid="invitation-not-found"]')).not.toBeNull();
  });

  it('on another account shows which one and offers to switch', async () => {
    render((r) => r.flush(PREVIEW));
    el.querySelector<HTMLButtonElement>('[data-testid="invitation-accept"]')!.click();
    http.expectOne('/api/invitations/accept').flush(...problem(403, { reason: 'EMAIL_MISMATCH', invitedEmail: 'c***@example.com' }));
    fixture.detectChanges();
    const box = el.querySelector('[data-testid="invitation-wrong-email"]')!;
    expect(box.textContent).toContain('c***@example.com');
    expect(box.textContent).toContain('otra@example.com');
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    el.querySelector<HTMLButtonElement>('[data-testid="switch-account"]')!.click();
    await fixture.whenStable();
    expect(auth.logout).toHaveBeenCalled();
    expect(navigate).toHaveBeenCalledWith(['/login'], { queryParams: { returnUrl: '/invitacion' } });
    expect(sessionStorage.getItem('pf.invitationToken')).toBe('tok-123'); // kept for the login round trip
  });

  it('tells an existing member', () => {
    render((r) => r.flush(PREVIEW));
    el.querySelector<HTMLButtonElement>('[data-testid="invitation-accept"]')!.click();
    http.expectOne('/api/invitations/accept').flush(...problem(409));
    fixture.detectChanges();
    expect(el.querySelector('[data-testid="invitation-member"]')!.textContent).toContain('Ya eres miembro');
  });
});
