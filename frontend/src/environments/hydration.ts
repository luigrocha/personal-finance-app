import { EnvironmentProviders, Provider } from '@angular/core';

/**
 * Real and mock builds are client-rendered: no hydration. The `demo` configuration (prerendered, ADR 0008) swaps
 * this file for `hydration.demo.ts`.
 */
export const HYDRATION_PROVIDERS: (Provider | EnvironmentProviders)[] = [];

/** Runs before the bootstrap; nothing to prepare without a prerendered page. */
export function prepareHydration(): void {
  // no prerendered markup in this build
}
