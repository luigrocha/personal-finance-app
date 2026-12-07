import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { API_BASE_URL } from '../../core/config/api-base-url';
import { LoginPage } from './login-page';

describe('LoginPage', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<LoginPage>;

  async function render(providers: { google: boolean; devLogin: boolean; demo: boolean }, returnUrl?: string, error?: string) {
    TestBed.configureTestingModule({
      imports: [LoginPage],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(), { provide: API_BASE_URL, useValue: '/api' }],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(LoginPage);
    if (returnUrl) fixture.componentRef.setInput('returnUrl', returnUrl);
    if (error) fixture.componentRef.setInput('error', error);
    fixture.detectChanges();
    http.expectOne('/api/auth/providers').flush(providers);
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  it('offers Google when the server has it', async () => {
    const el = await render({ google: true, devLogin: false, demo: false });
    expect(el.querySelector('[data-testid="login-google"]')?.textContent).toContain('Continuar con Google');
    expect(el.querySelector('[data-testid="dev-login-form"]')).toBeNull();
    expect(el.querySelector('[data-testid="demo-note"]')).toBeNull();
  });

  it('logs in by email in development and goes to the return URL', async () => {
    const el = await render({ google: false, devLogin: true, demo: false }, '/metas');
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    const input = el.querySelector<HTMLInputElement>('[data-testid="dev-login-email"]')!;
    input.value = 'ana@example.com';
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    el.querySelector<HTMLButtonElement>('[data-testid="dev-login-submit"]')!.click();
    const req = http.expectOne('/api/auth/dev-login');
    expect(req.request.body).toEqual({ email: 'ana@example.com' });
    req.flush({ id: 9, name: 'ana@example.com', email: 'ana@example.com', displayName: 'ana@example.com', avatarUrl: null, baseCurrency: 'BRL' });
    expect(navigate).toHaveBeenCalledWith('/metas');
  });

  it('demo: explains there is no real login and enters the demo', async () => {
    const el = await render({ google: false, devLogin: false, demo: true });
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    expect(el.querySelector('[data-testid="demo-note"]')?.textContent).toContain('Demo: datos de ejemplo, sin login real');
    expect(el.querySelector('[data-testid="login-google"]')).toBeNull();
    el.querySelector<HTMLButtonElement>('[data-testid="enter-demo"]')!.click();
    expect(navigate).toHaveBeenCalledWith('/');
  });

  it('explains a sign-up refused by the allow-list (/login?error=not-allowed)', async () => {
    const el = await render({ google: true, devLogin: false, demo: false }, undefined, 'not-allowed');
    expect(el.querySelector('[data-testid="login-error"]')?.textContent).toContain('Esta cuenta no tiene acceso a esta instalación');
  });
});
