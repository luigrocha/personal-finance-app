import { DOCUMENT } from '@angular/common';
import { ApplicationConfig, TransferState, inject, mergeApplicationConfig, provideAppInitializer } from '@angular/core';
import { BEFORE_APP_SERIALIZED } from '@angular/platform-server';
import { Router } from '@angular/router';
import { provideServerRendering, withRoutes } from '@angular/ssr';
import { CSR_CLASS, PRERENDERED_ROUTE_ATTR } from '../environments/hydration.demo';
import { appConfig } from './app.config';
import { serverRoutes } from './app.routes.server';
import { PRERENDERED_ON, localDay } from './core/services/prerender-state';

/**
 * Inline script at the end of <head> of a prerendered page, before the first paint (demo HTML only: GitHub Pages sends
 * no CSP; the nginx build is not prerendered and keeps its hash-pinned script-src):
 * - applies the theme chosen in this browser (ThemeService, localStorage), so a dark-mode user does not see the
 *   light page until the app starts;
 * - when this markup will not be used (served by a fallback for another route, or a tab viewing the demo as another
 *   persona: see `prepareHydration`), marks <html> with `pf-csr` so it is never painted (styles.scss hides it).
 */
function bootScript(route: string): string {
  return (
    `(function(){var d=document.documentElement;` +
    `try{var t=localStorage.getItem('pf.theme');if(t==='light'||t==='dark')d.setAttribute('data-theme',t)}catch(e){}` +
    `try{var b=new URL(document.baseURI).pathname,p=location.pathname,s=null;` +
    `if(b.slice(-1)==='/')b=b.slice(0,-1);if(b&&p.indexOf(b)===0)p=p.slice(b.length);` +
    `while(p.length>1&&p.slice(-1)==='/')p=p.slice(0,-1);if(!p)p='/';` +
    `try{s=sessionStorage.getItem('pf.persona')}catch(e){}` +
    `if(p!==${JSON.stringify(route)}||(s&&s!=='owner'))d.classList.add('${CSR_CLASS}')}catch(e){}})()`
  );
}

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
          const path = router.url.split(/[?#]/)[0] || '/';
          document.querySelector('app-root')?.setAttribute(PRERENDERED_ROUTE_ATTR, path);
          const script = document.createElement('script');
          script.textContent = bootScript(path);
          document.head.appendChild(script);
        };
      },
    },
  ],
};

export const config = mergeApplicationConfig(appConfig, serverConfig);
