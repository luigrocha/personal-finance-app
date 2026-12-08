import { Injector } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { AccountsApi } from '../../../core/api/accounts.api';
import { Account, AccountInput } from '../../../core/models';
import { NotificationService } from '../../../core/services/notification.service';

/**
 * Opens "Nueva cuenta" (dialog and forms loaded on demand) and creates the account. Resolves with the new account,
 * or null when cancelled or when the API refused it (the error interceptor already told the user why).
 */
export async function createAccountWithDialog(injector: Injector): Promise<Account | null> {
  const [{ MatDialog }, { AccountDialog }] = await Promise.all([import('@angular/material/dialog'), import('./account-dialog')]);
  const input = await firstValueFrom(
    injector.get(MatDialog).open<unknown, void, AccountInput>(AccountDialog, { width: '480px', maxWidth: '96vw', autoFocus: 'first-tabbable' }).afterClosed(),
  );
  if (!input) return null;
  try {
    const account = await firstValueFrom(injector.get(AccountsApi).create(input));
    injector.get(NotificationService).success($localize`:@@account.created:Cuenta «${account.name}:name:» creada`);
    return account;
  } catch {
    return null;
  }
}
