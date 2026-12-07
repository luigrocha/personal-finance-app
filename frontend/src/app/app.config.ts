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
import { EXTRA_INTERCEPTORS } from '../environments/extra-interceptors';
import { routes } from './app.routes';
import { authInterceptor, credentialsInterceptor } from './core/auth/auth.interceptor';
import { errorInterceptor } from './core/interceptors/error.interceptor';
import { loadingInterceptor } from './core/interceptors/loading.interceptor';

registerLocaleData(localeEs);

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideRouter(routes, withComponentInputBinding(), withViewTransitions(), withInMemoryScrolling({ scrollPositionRestoration: 'top' })),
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
        // Mock backend (mock configuration only). Must be last: it short-circuits the request.
        ...EXTRA_INTERCEPTORS,
      ]),
    ),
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
