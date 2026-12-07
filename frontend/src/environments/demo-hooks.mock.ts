import { loadMockBackend } from '../app/core/interceptors/mock-backend.interceptor';
import type { DemoHooks } from './demo-hooks.model';

/** Mock and demo builds: the persona switcher talks to the in-memory backend (same lazy chunk as the interceptor). */
export const DEMO_HOOKS: DemoHooks | null = {
  async setPersona(injector, key) {
    const { MockBackend } = await loadMockBackend();
    injector.get(MockBackend).setPersona(key);
  },
};
