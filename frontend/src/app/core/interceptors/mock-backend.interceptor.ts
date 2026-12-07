import { HttpErrorResponse, HttpEvent, HttpInterceptorFn, HttpResponse } from '@angular/common/http';
import { Injector, inject } from '@angular/core';
import { Observable, defer, delay, dematerialize, from, materialize, of, switchMap, throwError } from 'rxjs';
import { API_BASE_URL } from '../config/api-base-url';
import type { MockBackend } from '../mocks/mock-backend';

/** Simulated network latency, small enough to keep the demo snappy. */
const LATENCY_MS = 120;

/**
 * Session bootstrap calls (who am I, my spaces, my permissions in a space) answer without simulated latency: they
 * run one after another before any data request, so 3 × 120 ms would only delay the first paint of the demo.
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
 * Answers every request to the API base URL from the in-memory {@link MockBackend}.
 * Only registered when `environment.useMocks` is true.
 */
export const mockBackendInterceptor: HttpInterceptorFn = (req, next) => {
  const baseUrl = inject(API_BASE_URL);
  if (!req.url.startsWith(baseUrl)) {
    return next(req);
  }
  const injector = inject(Injector);
  return from(loadMockBackend()).pipe(
    switchMap((m) => defer(() => answer(injector.get(m.MockBackend), req, baseUrl))),
  );
};

function answer(backend: MockBackend, req: Parameters<HttpInterceptorFn>[0], baseUrl: string): Observable<HttpEvent<unknown>> {
  const params: Record<string, string | null> = {};
  for (const key of req.params.keys()) {
    params[key] = req.params.get(key);
  }
  const path = req.url.slice(baseUrl.length);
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
  // materialize/dematerialize so the delay also applies to errors.
  return result$.pipe(materialize(), delay(req.method === 'GET' && NO_LATENCY.test(path) ? 0 : LATENCY_MS), dematerialize());
}
