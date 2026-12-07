import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { API_BASE_URL } from '../../core/config/api-base-url';
import { Invitation } from '../../core/models';
import { NotificationService } from '../../core/services/notification.service';
import { provideActiveSpace } from '../../../testing/space';
import { InviteDialog, InviteDialogData } from './invite-dialog';

const DATA: InviteDialogData = {
  spaceName: 'Casa (test)',
  roles: ['ADMIN', 'EDITOR', 'VIEWER'],
  accounts: [
    { id: 7, name: 'Cuenta conjunta (test)', type: 'CHECKING', institution: 'OTHER', currency: 'BRL', owner: 'SELF' },
    { id: 8, name: 'Tarjeta (test)', type: 'CREDIT_CARD', institution: 'NUBANK', currency: 'BRL', owner: 'SELF' },
  ],
  canGrantAll: true,
};
const CREATED: Invitation = {
  id: 4, email: 'carla@example.com', role: 'VIEWER', accountScope: 'SELECTED', accountIds: [8], status: 'PENDING', invitedBy: 'Demo User',
  createdAt: '2030-01-01T10:00:00Z', expiresAt: '2030-01-08T10:00:00Z', acceptedAt: null, link: 'http://localhost:4200/invitacion/abc',
};

describe('InviteDialog', () => {
  let fixture: ComponentFixture<InviteDialog>;
  let http: HttpTestingController;
  let el: HTMLElement;
  const ref = { close: vi.fn() };
  const notifications = { success: vi.fn(), error: vi.fn() };

  function render(data: InviteDialogData = DATA) {
    TestBed.configureTestingModule({
      imports: [InviteDialog],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: API_BASE_URL, useValue: '/api' },
        provideActiveSpace([{ id: 5, name: 'Casa (test)', personal: false, baseCurrency: 'BRL', role: 'OWNER' }]),
        { provide: MAT_DIALOG_DATA, useValue: data },
        { provide: MatDialogRef, useValue: ref },
        { provide: NotificationService, useValue: notifications },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(InviteDialog);
    el = fixture.nativeElement;
    fixture.detectChanges();
  }

  const type = (selector: string, value: string) => {
    const input = el.querySelector<HTMLInputElement | HTMLSelectElement>(selector)!;
    input.value = value;
    input.dispatchEvent(new Event(input instanceof HTMLSelectElement ? 'change' : 'input'));
    fixture.detectChanges();
  };
  const sendButton = () => el.querySelector<HTMLButtonElement>('[data-testid="invite-send"]')!;

  afterEach(() => {
    http.verify();
    vi.clearAllMocks();
  });

  it('offers only the grantable roles, defaulting to Lector', () => {
    render();
    const options = Array.from(el.querySelectorAll<HTMLOptionElement>('[data-testid="invite-role"] option')).map((o) => o.value);
    expect(options).toEqual(['ADMIN', 'EDITOR', 'VIEWER']);
    expect(fixture.componentInstance.form.controls.role.value).toBe('VIEWER');
  });

  it('needs a valid email, and accounts when limited', () => {
    render();
    type('[data-testid="invite-email"]', 'not-an-email');
    expect(sendButton().disabled).toBe(true);
    type('[data-testid="invite-email"]', 'carla@example.com');
    expect(sendButton().disabled).toBe(false);
    fixture.componentInstance.scope.set('SELECTED');
    fixture.detectChanges();
    expect(sendButton().disabled).toBe(true);
    fixture.componentInstance.toggle(8, true);
    fixture.detectChanges();
    expect(sendButton().disabled).toBe(false);
    expect(fixture.componentInstance.request()).toEqual({ email: 'carla@example.com', role: 'VIEWER', accountScope: 'SELECTED', accountIds: [8] });
  });

  it('a member limited to some accounts must pick some', () => {
    render({ ...DATA, canGrantAll: false });
    expect(el.querySelector('[data-testid="invite-limit"]')).toBeNull();
    expect(el.querySelector('[data-testid="invite-account-7"]')).not.toBeNull();
    expect(fixture.componentInstance.scope()).toBe('SELECTED');
  });

  it('creates the invitation, shows the link and its expiry, and copies it', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });
    render();
    type('[data-testid="invite-email"]', ' carla@example.com ');
    type('[data-testid="invite-role"]', 'EDITOR');
    sendButton().click();
    const req = http.expectOne({ method: 'POST', url: '/api/spaces/5/invitations' });
    expect(req.request.body).toEqual({ email: 'carla@example.com', role: 'EDITOR' });
    req.flush(CREATED);
    fixture.detectChanges();
    expect(el.querySelector<HTMLInputElement>('[data-testid="invite-link"]')!.value).toBe('http://localhost:4200/invitacion/abc');
    expect(el.querySelector('[data-testid="invite-expiry"]')!.textContent).toContain('Expira el 08/01');

    await fixture.componentInstance.copy();
    expect(writeText).toHaveBeenCalledWith('http://localhost:4200/invitacion/abc');
    expect(notifications.success).toHaveBeenCalledWith('Enlace copiado');
    el.querySelector<HTMLButtonElement>('[data-testid="invite-done"]')!.click();
    expect(ref.close).toHaveBeenCalledWith(CREATED);
  });

  it('falls back to execCommand when the clipboard API is unavailable', async () => {
    Object.defineProperty(navigator, 'clipboard', { value: { writeText: vi.fn().mockRejectedValue(new Error('insecure')) }, configurable: true });
    const exec = vi.fn().mockReturnValue(true);
    Object.defineProperty(document, 'execCommand', { value: exec, configurable: true });
    render();
    fixture.componentInstance.created.set(CREATED);
    fixture.detectChanges();
    await fixture.componentInstance.copy();
    expect(exec).toHaveBeenCalledWith('copy');
    expect(fixture.componentInstance.copied()).toBe(true);
  });
});
