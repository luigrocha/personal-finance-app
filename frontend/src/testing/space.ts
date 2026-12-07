import { EnvironmentProviders, inject, makeEnvironmentProviders, provideEnvironmentInitializer } from '@angular/core';
import { Space } from '../app/core/models';
import { PermissionsService } from '../app/core/permissions/permissions.service';
import { SpaceService } from '../app/core/services/space.service';
import { TestPermissions } from './permissions';

/** A synthetic personal space, active by default in component and API specs. */
export const TEST_SPACE: Space = { id: 1, name: 'Personal', personal: true, baseCurrency: 'BRL', role: 'OWNER' };

/**
 * Makes `spaces` the loaded list (the first one, or the personal one, is active) without an HTTP round trip, with
 * {@link TestPermissions} (OWNER levels, no `/me` request) as the permissions: inject `PermissionsService` and cast
 * to `TestPermissions` to change them.
 */
export function provideActiveSpace(spaces: Space[] = [TEST_SPACE]): EnvironmentProviders {
  return makeEnvironmentProviders([
    TestPermissions,
    { provide: PermissionsService, useExisting: TestPermissions },
    provideEnvironmentInitializer(() => inject(SpaceService).setSpaces(spaces)),
  ]);
}
