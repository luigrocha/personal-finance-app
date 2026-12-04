import { HttpErrorResponse, HttpEvent, HttpInterceptorFn, HttpResponse } from '@angular/common/http';
import { inject } from '@angular/core';
import { Observable, delay, dematerialize, materialize, of, throwError } from 'rxjs';
import { API_BASE_URL } from '../config/api-base-url';
import { MockBackend } from '../mocks/mock-backend';

/** Simulated network latency, small enough to keep the demo snappy. */
const LATENCY_MS = 250;

/**
 * Answers every request to the API base URL from the in-memory {@link MockBackend}.
 * Only registered when `environment.useMocks` is true.
 */
export const mockBackendInterceptor: HttpInterceptorFn = (req, next) => {
  const baseUrl = inject(API_BASE_URL);
  if (!req.url.startsWith(baseUrl)) {
    return next(req);
  }
  const backend = inject(MockBackend);
  const params: Record<string, string | null> = {};
  for (const key of req.params.keys()) {
    params[key] = req.params.get(key);
  }
  const { status, body } = backend.handle({
    method: req.method,
    path: req.url.slice(baseUrl.length),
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
  return result$.pipe(materialize(), delay(LATENCY_MS), dematerialize());
};
