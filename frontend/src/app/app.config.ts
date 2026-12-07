import { registerLocaleData } from '@angular/common';
import { provideHttpClient, withFetch, withInterceptors, withXsrfConfiguration } from '@angular/common/http';
import localeEs from '@angular/common/locales/es';
import {
  ApplicationConfig,
  LOCALE_ID,
  isDevMode,
  provideBrowserGlobalErrorListeners,
} from '@angular/core';
import { MAT_ICON_DEFAULT_OPTIONS } from '@angular/material/icon';
import { provideRouter, withComponentInputBinding, withInMemoryScrolling, withViewTransitions } from '@angular/router';
import { provideServiceWorker } from '@angular/service-worker';
import { provideEchartsCore } from 'ngx-echarts';
import { HYDRATION_PROVIDERS } from '../environments/hydration';
import { MOCK_HTTP_PROVIDERS } from '../environments/mock-http';
import { routes } from './app.routes';
import { authInterceptor, credentialsInterceptor } from './core/auth/auth.interceptor';
import { errorInterceptor } from './core/interceptors/error.interceptor';
import { loadingInterceptor } from './core/interceptors/loading.interceptor';

registerLocaleData(localeEs);

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideRouter(
      routes,
      withComponentInputBinding(),
      // No transition for the first navigation: nothing to animate from, and it costs a screen capture at startup.
      withViewTransitions({ skipInitialTransition: true }),
      withInMemoryScrolling({ scrollPositionRestoration: 'top' }),
    ),
    provideHttpClient(
      withFetch(),
      // Same-origin requests: Angular copies the XSRF-TOKEN cookie into X-XSRF-TOKEN (Spring Security's names).
      withXsrfConfiguration({ cookieName: 'XSRF-TOKEN', headerName: 'X-XSRF-TOKEN' }),
      withInterceptors([
        // Cross-origin dev backend: cookies + XSRF header (no-op for same-origin builds).
        credentialsInterceptor,
        loadingInterceptor,
        errorInterceptor,
        // 401 → /login?returnUrl=…
        authInterceptor,
      ]),
    ),
    // Mock and demo builds: the in-memory backend replaces the network backend, behind every interceptor.
    ...MOCK_HTTP_PROVIDERS,
    // Demo build: hydration of the prerendered pages (with the HTTP transfer cache).
    ...HYDRATION_PROVIDERS,
    provideEchartsCore({ echarts: () => import('./core/config/echarts').then((m) => m.default) }),
    { provide: LOCALE_ID, useValue: 'es' },
    { provide: MAT_ICON_DEFAULT_OPTIONS, useValue: { fontSet: 'material-symbols-outlined' } },
    // Form fields set appearance="outline" in the templates: a MAT_FORM_FIELD_DEFAULT_OPTIONS provider here would
    // pull MatFormField and @angular/forms into the initial bundle.
    provideServiceWorker('ngsw-worker.js', {
      enabled: !isDevMode(),
      registrationStrategy: 'registerWhenStable:30000',
    }),
  ],
};
