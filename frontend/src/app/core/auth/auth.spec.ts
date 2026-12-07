import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, RedirectCommand, Router, RouterStateSnapshot, UrlTree, convertToParamMap, provideRouter } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { API_BASE_URL } from '../config/api-base-url';
import { CurrentUser } from '../models';
import { authGuard } from './auth.guard';
import { authInterceptor, credentialsInterceptor, sessionProbeContext } from './auth.interceptor';
import { readSessionHint, writeSessionHint } from './session-hint';
import { AuthService } from './auth.service';
import { initials } from './initials';
import { forgetInvitationToken, pendingInvitationToken, rememberInvitationToken, stashInvitationToken } from './pending-invitation';
import { clearServiceWorkerDataCaches } from './sw-data-cache';

const USER: CurrentUser = { id: 7, name: 'Ana Example', email: 'ana@example.com', displayName: 'Ana Example', avatarUrl: null, baseCurrency: 'BRL' };
const tick = () => new Promise((resolve) => setTimeout(resolve));

function setup(baseUrl = '/api/v1') {
  TestBed.configureTestingModule({
    providers: [
      provideRouter([]),
      provideHttpClient(withInterceptors([credentialsInterceptor, authInterceptor])),
      provideHttpClientTesting(),
      { provide: API_BASE_URL, useValue: baseUrl },
    ],
  });
  return { http: TestBed.inject(HttpTestingController), auth: TestBed.inject(AuthService) };
}

function runGuard(url: string): Promise<boolean | UrlTree> {
  return TestBed.runInInjectionContext(
    () => authGuard({} as ActivatedRouteSnapshot, { url } as RouterStateSnapshot) as Promise<boolean | UrlTree>,
  );
}

describe('AuthService', () => {
  afterEach(() => sessionStorage.clear());

  it('is authenticated when /me answers, with one request for concurrent checks', async () => {
    const { http, auth } = setup();
    const a = auth.check();
    const b = auth.check();
    http.expectOne('/api/v1/me').flush(USER);
    expect(await a).toEqual(USER);
    expect(await b).toEqual(USER);
    expect(auth.user()?.email).toBe('ana@example.com');
    expect(auth.isAuthenticated()).toBe(true);
  });

  it('is anonymous on 401, and unknown when the server cannot be reached', async () => {
    const { http, auth } = setup();
    const offline = auth.check();
    http.expectOne('/api/v1/me').error(new ProgressEvent('error'), { status: 0 });
    expect(await offline).toBeNull();
    expect(auth.isAnonymous()).toBe(false);

    const denied = auth.check();
    http.expectOne('/api/v1/me').flush(null, { status: 401, statusText: 'Unauthorized' });
    expect(await denied).toBeNull();
    expect(auth.isAnonymous()).toBe(true);
  });

  it('logs out on the server and forgets the user', async () => {
    const { http, auth } = setup();
    const check = auth.check();
    http.expectOne('/api/v1/me').flush(USER);
    await check;
    const done = auth.logout();
    const req = http.expectOne('/api/v1/auth/logout');
    expect(req.request.method).toBe('POST');
    req.flush(null, { status: 204, statusText: 'No Content' });
    await done;
    expect(auth.user()).toBeNull();
    expect(auth.isAnonymous()).toBe(true);
  });

  it('dev login stores the user', async () => {
    const { http, auth } = setup();
    const login = firstValueFrom(auth.devLogin('ana@example.com'));
    const req = http.expectOne('/api/v1/auth/dev-login');
    expect(req.request.body).toEqual({ email: 'ana@example.com' });
    req.flush(USER);
    await login;
    expect(auth.isAuthenticated()).toBe(true);
  });

  it('before logging in, tells the backend which invitation link this tab follows (security review 2, N1)', async () => {
    const { http, auth } = setup();
    rememberInvitationToken('tok-123');
    const login = firstValueFrom(auth.devLogin('ana@example.com'));
    const pending = http.expectOne({ method: 'POST', url: '/api/v1/auth/pending-invitation' });
    expect(pending.request.body).toEqual({ token: 'tok-123' });
    pending.flush(null, { status: 204, statusText: 'No Content' });
    await tick();
    http.expectOne('/api/v1/auth/dev-login').flush(USER);
    await login;
    expect(auth.isAuthenticated()).toBe(true);
  });

  it('logs in even when remembering the invitation fails', async () => {
    const { http, auth } = setup();
    rememberInvitationToken('tok-123');
    const login = firstValueFrom(auth.devLogin('ana@example.com'));
    http.expectOne('/api/v1/auth/pending-invitation').flush(null, { status: 429, statusText: 'Too Many Requests' });
    await tick();
    http.expectOne('/api/v1/auth/dev-login').flush(USER);
    await expect(login).resolves.toEqual(USER);
  });

  it('remembers only in-app return URLs, once', () => {
    const { auth } = setup();
    auth.rememberReturnUrl('/metas?x=1');
    expect(auth.consumeReturnUrl()).toBe('/metas?x=1');
    expect(auth.consumeReturnUrl()).toBeNull();
    auth.rememberReturnUrl('https://evil.example/');
    expect(auth.consumeReturnUrl()).toBeNull();
  });
});

describe('authGuard', () => {
  afterEach(() => sessionStorage.clear());

  it('lets a logged-in user through', async () => {
    const { http } = setup();
    const result = runGuard('/metas');
    http.expectOne('/api/v1/me').flush(USER);
    expect(await result).toBe(true);
  });

  it('sends an anonymous user to /login with the return URL', async () => {
    const { http } = setup();
    const result = runGuard('/metas');
    http.expectOne('/api/v1/me').flush(null, { status: 401, statusText: 'Unauthorized' });
    expect(TestBed.inject(Router).serializeUrl((await result) as UrlTree)).toBe('/login?returnUrl=%2Fmetas');
  });

  it('resumes the URL saved before the Google redirect', async () => {
    const { http, auth } = setup();
    auth.rememberReturnUrl('/viajes');
    const result = runGuard('/');
    http.expectOne('/api/v1/me').flush(USER);
    expect(TestBed.inject(Router).serializeUrl((await result) as UrlTree)).toBe('/viajes');
  });
});

describe('auth interceptors', () => {
  it('a 401 from the API goes to /login keeping the current URL', async () => {
    const { http, auth } = setup();
    const router = TestBed.inject(Router);
    const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    TestBed.inject(HttpClient).get('/api/v1/goals').subscribe({ error: () => undefined });
    http.expectOne('/api/v1/goals').flush(null, { status: 401, statusText: 'Unauthorized' });
    await tick();
    expect(auth.isAnonymous()).toBe(true);
    expect(navigate).toHaveBeenCalledWith(['/login'], { queryParams: {} });
  });

  it('a 401 on a session bootstrap probe neither redirects nor ends the session (the /me check decides)', async () => {
    const { http, auth } = setup();
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    TestBed.inject(HttpClient).get('/api/v1/spaces', { context: sessionProbeContext() }).subscribe({ error: () => undefined });
    http.expectOne('/api/v1/spaces').flush(null, { status: 401, statusText: 'Unauthorized' });
    await tick();
    expect(auth.isAnonymous()).toBe(false);
    expect(navigate).not.toHaveBeenCalled();
  });

  it('keeps a session hint only while the session lasts', async () => {
    const { http, auth } = setup();
    writeSessionHint(4);
    expect(readSessionHint()).toBe(4);
    const check = auth.check();
    http.expectOne('/api/v1/me').flush(null, { status: 401, statusText: 'Unauthorized' });
    await check;
    expect(readSessionHint()).toBeNull();
    writeSessionHint(4);
    auth.markUnauthenticated();
    expect(readSessionHint()).toBeNull();
  });

  it('cross-origin dev API: sends cookies and the XSRF header on writes', () => {
    document.cookie = 'XSRF-TOKEN=abc123; path=/';
    const { http } = setup('http://localhost:8080/api/v1');
    const client = TestBed.inject(HttpClient);
    client.get('http://localhost:8080/api/v1/goals').subscribe();
    client.post('http://localhost:8080/api/v1/goals', {}).subscribe();
    client.get('https://other.example/x').subscribe();

    const get = http.expectOne((r) => r.method === 'GET' && r.url === 'http://localhost:8080/api/v1/goals');
    expect(get.request.withCredentials).toBe(true);
    expect(get.request.headers.has('X-XSRF-TOKEN')).toBe(false);
    const post = http.expectOne((r) => r.method === 'POST');
    expect(post.request.withCredentials).toBe(true);
    expect(post.request.headers.get('X-XSRF-TOKEN')).toBe('abc123');
    expect(http.expectOne('https://other.example/x').request.withCredentials).toBe(false);
    document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/';
  });
});

describe('initials', () => {
  it('uses the first and last words, or the email user', () => {
    expect(initials('Ana María Example')).toBe('AE');
    expect(initials('eva@example.com')).toBe('E');
    expect(initials('')).toBe('?');
  });
});

describe('service worker data caches (security review #1)', () => {
  const NAMES = ['ngsw:/:db:control', 'ngsw:/:1a2b:assets:app:cache', 'ngsw:/:1a2b:data:api-read:cache', 'ngsw:/:1a2b:data:api-read:lru', 'other-cache'];
  let deleted: string[];

  function stubCaches(names = NAMES) {
    deleted = [];
    vi.stubGlobal('caches', {
      keys: vi.fn().mockResolvedValue(names),
      delete: vi.fn((name: string) => {
        deleted.push(name);
        return Promise.resolve(true);
      }),
    });
  }

  afterEach(() => vi.unstubAllGlobals());

  it('deletes only the ngsw data caches, keeping the app shell', async () => {
    stubCaches();
    await clearServiceWorkerDataCaches();
    expect(deleted).toEqual(['ngsw:/:1a2b:data:api-read:cache', 'ngsw:/:1a2b:data:api-read:lru']);
  });

  it('never throws: no Cache Storage, or a failing one', async () => {
    vi.stubGlobal('caches', undefined);
    await expect(clearServiceWorkerDataCaches()).resolves.toBeUndefined();
    vi.stubGlobal('caches', { keys: vi.fn().mockRejectedValue(new Error('SecurityError')) });
    await expect(clearServiceWorkerDataCaches()).resolves.toBeUndefined();
  });

  it('runs on logout, even when the server call fails', async () => {
    stubCaches();
    const { http, auth } = setup();
    const done = auth.logout().catch(() => undefined);
    http.expectOne('/api/v1/auth/logout').flush(null, { status: 500, statusText: 'Error' });
    await done;
    expect(deleted).toContain('ngsw:/:1a2b:data:api-read:cache');
  });

  it('runs on a 401 from /me and from any other API call', async () => {
    stubCaches();
    const { http, auth } = setup();
    const check = auth.check();
    http.expectOne('/api/v1/me').flush(null, { status: 401, statusText: 'Unauthorized' });
    await check;
    await tick();
    expect(deleted.length).toBe(2);

    stubCaches();
    vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    TestBed.inject(HttpClient).get('/api/v1/goals').subscribe({ error: () => undefined });
    http.expectOne('/api/v1/goals').flush(null, { status: 401, statusText: 'Unauthorized' });
    await tick();
    expect(deleted.length).toBe(2);
  });
});

describe('invitation links', () => {
  afterEach(() => sessionStorage.clear());

  it('/invitacion/:token keeps the token in this tab and continues on /invitacion, replacing the URL (N6)', () => {
    setup();
    const route = { paramMap: convertToParamMap({ token: 'abc_DEF-123' }) } as ActivatedRouteSnapshot;
    const result = TestBed.runInInjectionContext(() => stashInvitationToken(route, {} as RouterStateSnapshot));
    expect(result).toBeInstanceOf(RedirectCommand);
    const command = result as RedirectCommand;
    expect(TestBed.inject(Router).serializeUrl(command.redirectTo as UrlTree)).toBe('/invitacion');
    expect(command.navigationBehaviorOptions?.replaceUrl).toBe(true);
    expect(pendingInvitationToken()).toBe('abc_DEF-123');
    forgetInvitationToken();
    expect(pendingInvitationToken()).toBeNull();
  });

  it('ignores malformed tokens', () => {
    rememberInvitationToken('not a token/../x');
    expect(pendingInvitationToken()).toBeNull();
    sessionStorage.setItem('pf.invitationToken', '<script>');
    expect(pendingInvitationToken()).toBeNull();
  });
});
