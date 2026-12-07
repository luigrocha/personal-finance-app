import type { DemoHooks } from './demo-hooks.model';

/**
 * Real builds: no mock backend, so no hooks. The `mock` and `demo` configurations swap this file for
 * `demo-hooks.mock.ts` (like `extra-interceptors.ts`), so the mock never ends up in a real build.
 */
export const DEMO_HOOKS: DemoHooks | null = null;
