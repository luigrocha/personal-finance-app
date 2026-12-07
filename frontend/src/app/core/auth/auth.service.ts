import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable, firstValueFrom, shareReplay, tap } from 'rxjs';
import { environment } from '../../../environments/environment';
import { API_BASE_URL } from '../config/api-base-url';
import { AuthProviders, CurrentUser } from '../models';
import { clearServiceWorkerDataCaches } from './sw-data-cache';

/** Where the app goes back to after the Google round trip (the backend always lands on `/`). */
const RETURN_URL_KEY = 'pf.returnUrl';

/**
 * - `unknown`: not asked yet, or the server could not answer (offline): pages decide.
 * - `anonymous`: the API answered 401.
 */
type AuthState = { status: 'unknown' } | { status: 'anonymous' } | { status: 'authenticated'; user: CurrentUser };

/**
 * Session of the current user (ADR 0009). The session itself is an HttpOnly cookie handled by the backend:
 * the browser never sees a token, so "logged in" simply means `GET /me` answers 200.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = inject(API_BASE_URL);

  private readonly state = signal<AuthState>({ status: 'unknown' });
  private pending: Promise<CurrentUser | null> | null = null;
  private providers$: Observable<AuthProviders> | null = null;

  /** The logged-in user, or null. */
  readonly user = computed(() => {
    const s = this.state();
    return s.status === 'authenticated' ? s.user : null;
  });
  readonly isAuthenticated = computed(() => this.state().status === 'authenticated');
  readonly isAnonymous = computed(() => this.state().status === 'anonymous');
  /** True once the login providers say there is no real login (demo build / permit-all backend). */
  readonly isDemo = signal(environment.useMocks);

  /** Asks the server who is logged in (once; concurrent callers share the request). 401 → null. */
  check(): Promise<CurrentUser | null> {
    const s = this.state();
    if (s.status === 'authenticated') return Promise.resolve(s.user);
    if (s.status === 'anonymous') return Promise.resolve(null);
    this.pending ??= firstValueFrom(this.http.get<CurrentUser>(`${this.baseUrl}/me`))
      .then((user) => {
        this.state.set({ status: 'authenticated', user });
        return user;
      })
      .catch((error: unknown) => {
        if (error instanceof HttpErrorResponse && error.status === 401) {
          this.state.set({ status: 'anonymous' });
          void clearServiceWorkerDataCaches();
        }
        return null;
      })
      .finally(() => (this.pending = null));
    return this.pending;
  }

  /** Login methods offered by the server (cached). */
  providers(): Observable<AuthProviders> {
    this.providers$ ??= this.http.get<AuthProviders>(`${this.baseUrl}/auth/providers`).pipe(
      tap((p) => this.isDemo.set(p.demo)),
      shareReplay({ bufferSize: 1, refCount: false }),
    );
    return this.providers$;
  }

  /** Full-page redirect to the backend, which runs the Google authorization code flow. */
  loginWithGoogle(returnUrl: string | null): void {
    this.rememberReturnUrl(returnUrl);
    window.location.assign(`${environment.authBaseUrl}/oauth2/authorization/google`);
  }

  /** Development only (`app.security.mode=dev-login`): logs in as / creates the user with that email. */
  devLogin(email: string): Observable<CurrentUser> {
    return this.http
      .post<CurrentUser>(`${this.baseUrl}/auth/dev-login`, { email })
      .pipe(tap((user) => this.state.set({ status: 'authenticated', user })));
  }

  /**
   * Ends the session on the server (cookie deleted there) and forgets the user here, including any API
   * response a service worker may still hold in Cache Storage (security review #1).
   */
  async logout(): Promise<void> {
    try {
      await firstValueFrom(this.http.post<void>(`${this.baseUrl}/auth/logout`, null));
    } finally {
      this.state.set({ status: 'anonymous' });
      await clearServiceWorkerDataCaches();
    }
  }

  /** Demo: "Entrar a la demo" — the next check asks `/me` again (always the demo user). */
  reset(): void {
    this.state.set({ status: 'unknown' });
  }

  /** An API call answered 401: the session expired or was closed elsewhere. */
  markUnauthenticated(): void {
    this.state.set({ status: 'anonymous' });
    void clearServiceWorkerDataCaches();
  }

  rememberReturnUrl(url: string | null): void {
    if (url && url.startsWith('/') && !url.startsWith('/login')) {
      sessionStorage.setItem(RETURN_URL_KEY, url);
    } else {
      sessionStorage.removeItem(RETURN_URL_KEY);
    }
  }

  /** The URL saved before the Google redirect, once. */
  consumeReturnUrl(): string | null {
    const url = sessionStorage.getItem(RETURN_URL_KEY);
    sessionStorage.removeItem(RETURN_URL_KEY);
    return url;
  }
}
