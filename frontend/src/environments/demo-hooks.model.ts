import type { Injector } from '@angular/core';
import type { PersonaKey } from '../app/core/demo/personas';

/** Hooks into the in-browser mock backend, for demo-only UI (the persona switcher). */
export interface DemoHooks {
  /** Makes the mock backend answer as this persona from the next request on. */
  setPersona(injector: Injector, key: PersonaKey): Promise<void>;
}
