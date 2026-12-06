import { Injectable, Injector, inject } from '@angular/core';
import type { MatSnackBarConfig } from '@angular/material/snack-bar';

/**
 * Toasts. MatSnackBar (and the CDK overlay it needs) is loaded on the first message, so it stays out of the
 * initial bundle.
 */
@Injectable({ providedIn: 'root' })
export class NotificationService {
  private readonly injector = inject(Injector);

  success(message: string): void {
    void this.open(message, undefined, { duration: 3000, panelClass: 'snack-success' });
  }

  error(message: string): void {
    void this.open(message, $localize`:@@common.close:Cerrar`, { duration: 6000, panelClass: 'snack-error' });
  }

  private async open(message: string, action: string | undefined, config: MatSnackBarConfig): Promise<void> {
    const { MatSnackBar } = await import('@angular/material/snack-bar');
    this.injector.get(MatSnackBar).open(message, action, config);
  }
}
