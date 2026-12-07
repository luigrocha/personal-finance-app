import { ApplicationRef, PLATFORM_ID, TransferState } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { CSR_CLASS, PRERENDERED_ROUTE_ATTR, prepareHydration } from '../../../environments/hydration.demo';
import { storePersona } from '../demo/personas';
import { apiPath } from '../demo/mock-http-backend';
import { PRERENDERED_ON, PrerenderState, localDay } from './prerender-state';
import { ThemeService } from './theme.service';

/** Prerendered demo (ADR 0008): platform guards and the hand-over from the prerendered HTML to the app. */
describe('prerendered demo', () => {
  describe('PrerenderState', () => {
    function setUp(builtOn: string | null, platform = 'browser'): PrerenderState {
      TestBed.configureTestingModule({ providers: [{ provide: PLATFORM_ID, useValue: platform }] });
      if (builtOn !== null) TestBed.inject(TransferState).set(PRERENDERED_ON, builtOn);
      return TestBed.inject(PrerenderState);
    }
    const settle = async () => {
      await TestBed.inject(ApplicationRef).whenStable();
      await new Promise((resolve) => setTimeout(resolve, 300));
    };

    it('asks for fresh data once the app is idle when the page was prerendered on another day', async () => {
      const state = setUp('2001-01-01');
      expect(state.refresh()).toBe(0);
      await settle();
      expect(state.refresh()).toBe(1);
    });

    it('keeps the prerendered data of today', async () => {
      const state = setUp(localDay());
      await settle();
      expect(state.refresh()).toBe(0);
    });

    it('does nothing without a prerender (SPA builds) or while prerendering', async () => {
      expect(setUp(null).refresh()).toBe(0);
      TestBed.resetTestingModule();
      const server = setUp('2001-01-01', 'server');
      await settle();
      expect(server.refresh()).toBe(0);
    });

    it('formats the local day', () => {
      expect(localDay(new Date(2026, 0, 5, 23, 30))).toBe('2026-01-05');
    });
  });

  describe('prepareHydration', () => {
    afterEach(() => {
      document.body.replaceChildren();
      document.head.querySelector('base')?.remove();
      storePersona('owner');
      history.replaceState(null, '', '/');
    });

    function page(rendered: string, url: string): HTMLElement {
      const base = document.createElement('base');
      base.href = '/demo/';
      document.head.appendChild(base);
      history.replaceState(null, '', url);
      document.body.innerHTML = `<app-root ngh="0" ${PRERENDERED_ROUTE_ATTR}="${rendered}"><main>prerendered</main></app-root><script id="ng-state" type="application/json">{}</script>`;
      return document.querySelector('app-root')!;
    }

    it('keeps the prerendered page of the route in the address bar (under the base href, with or without a slash)', () => {
      expect(page('/', '/demo/').textContent).toBe('prerendered');
      prepareHydration();
      expect(document.querySelector('app-root')!.textContent).toBe('prerendered');
      expect(document.getElementById('ng-state')).not.toBeNull();

      const login = page('/login', '/demo/login/');
      prepareHydration();
      expect(login.getAttribute('ngh')).toBe('0');
    });

    it('drops it when a fallback served another route (deep link): the app renders from scratch', () => {
      const root = page('/', '/demo/metas');
      prepareHydration();
      expect(root.childNodes).toHaveLength(0);
      expect(root.hasAttribute('ngh')).toBe(false);
      expect(document.getElementById('ng-state')).toBeNull();
    });

    it('drops it when the tab views the demo as another persona (the prerender is the owner)', () => {
      storePersona('viewer');
      const root = page('/', '/demo/');
      prepareHydration();
      expect(root.childNodes).toHaveLength(0);
    });

    it('follows the inline script of the page: a hidden prerender (pf-csr) is dropped and shown again empty', () => {
      const root = page('/', '/demo/');
      document.documentElement.classList.add(CSR_CLASS);
      prepareHydration();
      expect(root.childNodes).toHaveLength(0);
      expect(document.documentElement.classList.contains(CSR_CLASS)).toBe(false);
    });

    it('leaves a page that was not prerendered alone', () => {
      document.body.innerHTML = '<app-root></app-root>';
      expect(() => prepareHydration()).not.toThrow();
    });
  });

  it('the mock backend recognises API URLs made absolute by the server platform', () => {
    expect(apiPath('/api/v1/spaces/1/me', '/api/v1')).toBe('/spaces/1/me');
    expect(apiPath('http://ng-localhost/api/v1/me', '/api/v1')).toBe('/me');
    expect(apiPath('https://fonts.example.com/css', '/api/v1')).toBeNull();
    expect(apiPath('http://localhost:8080/api/v1/me', 'http://localhost:8080/api/v1')).toBe('/me');
  });

  it('ThemeService does not write the theme into a prerendered page (the inline script applies the stored one)', () => {
    TestBed.configureTestingModule({ providers: [{ provide: PLATFORM_ID, useValue: 'server' }] });
    document.body.removeAttribute('style');
    delete document.body.dataset['theme'];
    TestBed.inject(ThemeService);
    TestBed.tick();
    expect(document.body.style.colorScheme).toBe('');
    expect(document.body.dataset['theme']).toBeUndefined();
  });
});
