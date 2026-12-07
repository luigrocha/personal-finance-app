import { HttpBackend } from '@angular/common/http';
import { Provider } from '@angular/core';
import { MockHttpBackend, preloadMockBackend } from '../app/core/demo/mock-http-backend';

// Mock build only: fetch the in-memory backend chunk while the app boots.
preloadMockBackend();

/** The in-memory backend replaces HttpClient's network backend (after every interceptor). */
export const MOCK_HTTP_PROVIDERS: Provider[] = [{ provide: HttpBackend, useClass: MockHttpBackend }];
