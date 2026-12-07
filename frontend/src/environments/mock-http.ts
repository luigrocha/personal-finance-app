import { Provider } from '@angular/core';

/**
 * HTTP providers per build configuration. Empty by default (HttpClient talks to the API); the `mock` and `demo`
 * configurations swap this file for `mock-http.mock.ts`, so the fake backend and its fixtures are never bundled
 * into real builds.
 */
export const MOCK_HTTP_PROVIDERS: Provider[] = [];
