import { EnvironmentProviders, inject, provideEnvironmentInitializer } from '@angular/core';
import { Space } from '../app/core/models';
import { SpaceService } from '../app/core/services/space.service';

/** A synthetic personal space, active by default in component and API specs. */
export const TEST_SPACE: Space = { id: 1, name: 'Personal', personal: true, baseCurrency: 'BRL', role: 'OWNER' };

/** Makes `spaces` the loaded list (the first one, or the personal one, is active) without an HTTP round trip. */
export function provideActiveSpace(spaces: Space[] = [TEST_SPACE]): EnvironmentProviders {
  return provideEnvironmentInitializer(() => inject(SpaceService).setSpaces(spaces));
}
