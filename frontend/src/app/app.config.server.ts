import { DOCUMENT } from '@angular/common';
import { ApplicationConfig, TransferState, inject, mergeApplicationConfig, provideAppInitializer } from '@angular/core';
import { BEFORE_APP_SERIALIZED } from '@angular/platform-server';
import { Router } from '@angular/router';
import { provideServerRendering, withRoutes } from '@angular/ssr';
import { PRERENDERED_ROUTE_ATTR } from '../environments/hydration.demo';
import { appConfig } from './app.config';
import { serverRoutes } from './app.routes.server';
import { PRERENDERED_ON, localDay } from './core/services/prerender-state';

/**
 * Before the first paint of a prerendered page: the theme chosen in this browser (ThemeService, localStorage), so a
 * dark-mode user does not see the light page until the app starts. Demo HTML only (GitHub Pages has no CSP; the
 * nginx build is not prerendered and keeps its hash-pinned script-src).
 */
const THEME_SCRIPT = `try{var t=localStorage.getItem('pf.theme');if(t==='light'||t==='dark')document.documentElement.setAttribute('data-theme',t)}catch(e){}`;

const serverConfig: ApplicationConfig = {
  providers: [
    provideServerRendering(withRoutes(serverRoutes)),
    provideAppInitializer(() => inject(TransferState).set(PRERENDERED_ON, localDay())),
    {
      provide: BEFORE_APP_SERIALIZED,
      multi: true,
      useFactory: () => {
        const document = inject(DOCUMENT);
        const router = inject(Router);
        return () => {
          const path = router.url.split(/[?#]/)[0];
          document.querySelector('app-root')?.setAttribute(PRERENDERED_ROUTE_ATTR, path === '' ? '/' : path);
          const script = document.createElement('script');
          script.textContent = THEME_SCRIPT;
          document.head.appendChild(script);
        };
      },
    },
  ],
};

export const config = mergeApplicationConfig(appConfig, serverConfig);
