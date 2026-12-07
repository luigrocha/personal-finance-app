import { isPlatformServer } from '@angular/common';
import { FetchBackend, HttpBackend, HttpErrorResponse, HttpEvent, HttpRequest, HttpResponse } from '@angular/common/http';
import { Injectable, Injector, PLATFORM_ID, inject } from '@angular/core';
import { Observable, defer, delay, dematerialize, from, materialize, of, switchMap, throwError } from 'rxjs';
import { API_BASE_URL } from '../config/api-base-url';
import type { MockBackend } from '../mocks/mock-backend';

/** Simulated network latency, small enough to keep the demo snappy. */
const LATENCY_MS = 120;

/**
 * Session bootstrap calls (who am I, my spaces, my permissions in a space) answer without simulated latency: they
 * run before any data request, so the latency would only delay the first paint of the demo.
 */
const NO_LATENCY = /^\/(me|auth\/providers|spaces|spaces\/\d+\/me)$/;

/**
 * The mock backend and its synthetic data are loaded on the first request, in their own chunk, so they do not
 * weigh on the initial bundle of the demo.
 */
let backendModule: Promise<typeof import('../mocks/mock-backend')> | null = null;
export const loadMockBackend = () => (backendModule ??= import('../mocks/mock-backend'));

/** Starts downloading the mock chunk as soon as the app boots, in parallel with the first route. */
export function preloadMockBackend(): void {
  void loadMockBackend();
}

/**
 * Mock and demo builds: the HTTP backend of `HttpClient`, answering every request to the API base URL from the
 * in-memory {@link MockBackend} (anything else goes to the network). Being the backend, not an interceptor, it sits
 * behind every interceptor: the auth/error/loading ones see its answers like real ones, and in the prerendered demo
 * Angular's HTTP transfer cache (a root interceptor, always last in the chain) can store and replay them.
 */
@Injectable()
export class MockHttpBackend implements HttpBackend {
  private readonly baseUrl = inject(API_BASE_URL);
  private readonly injector = inject(Injector);
  private readonly network = inject(FetchBackend);
  /** Prerendering (Node): no simulated latency, it would only slow the build down. */
  private readonly latency = isPlatformServer(inject(PLATFORM_ID)) ? 0 : LATENCY_MS;

  handle(req: HttpRequest<unknown>): Observable<HttpEvent<unknown>> {
    const path = apiPath(req.url, this.baseUrl);
    if (path === null) {
      return this.network.handle(req);
    }
    return from(loadMockBackend()).pipe(
      switchMap((m) => defer(() => this.answer(this.injector.get(m.MockBackend), req, path))),
    );
  }

  private answer(backend: MockBackend, req: HttpRequest<unknown>, path: string): Observable<HttpEvent<unknown>> {
    const params: Record<string, string | null> = {};
    for (const key of req.params.keys()) {
      params[key] = req.params.get(key);
    }
    const { status, body } = backend.handle({
      method: req.method,
      path,
      params,
      body: req.body,
    });

    const result$: Observable<HttpEvent<unknown>> =
      status < 400
        ? of(new HttpResponse({ status, body, url: req.urlWithParams }))
        : throwError(
            () =>
              new HttpErrorResponse({
                status,
                error: body,
                url: req.urlWithParams,
                headers: undefined,
                statusText: 'Mock error',
              }),
          );
    const wait = req.method === 'GET' && NO_LATENCY.test(path) ? 0 : this.latency;
    // materialize/dematerialize so the delay also applies to errors.
    return result$.pipe(materialize(), delay(wait), dematerialize());
  }
}

/**
 * Path of an API URL relative to the base URL (`/spaces/1/me`), or null for any other URL. While prerendering,
 * Angular's server platform makes relative URLs absolute (`http://ng-localhost/api/v1/me`) before the backend
 * sees them: with a relative base URL, the origin is ignored.
 */
export function apiPath(url: string, baseUrl: string): string | null {
  const relative = baseUrl.startsWith('/') ? url.replace(/^[a-z][a-z0-9+.-]*:\/\/[^/]+/i, '') : url;
  return relative.startsWith(baseUrl) ? relative.slice(baseUrl.length) : null;
}
