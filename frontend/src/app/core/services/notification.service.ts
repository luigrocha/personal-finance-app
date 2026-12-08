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

  /** Neutral news the user should read but need not act on (e.g. why they landed on another page). */
  info(message: string): void {
    void this.open(message, $localize`:@@common.close:Cerrar`, { duration: 6000 });
  }

  error(message: string): void {
    void this.open(message, $localize`:@@common.close:Cerrar`, { duration: 6000, panelClass: 'snack-error' });
  }

  /**
   * A done action that can be taken back cheaply: the message with "Deshacer" for a few seconds. Resolves true when
   * the user chose to undo.
   */
  async undoable(message: string): Promise<boolean> {
    const { MatSnackBar } = await import('@angular/material/snack-bar');
    const ref = this.injector.get(MatSnackBar).open(message, $localize`:@@common.undo:Deshacer`, { duration: 6000, panelClass: 'snack-success' });
    return new Promise((resolve) => {
      ref.onAction().subscribe(() => resolve(true));
      ref.afterDismissed().subscribe((info) => {
        if (!info.dismissedByAction) resolve(false);
      });
    });
  }

  private async open(message: string, action: string | undefined, config: MatSnackBarConfig): Promise<void> {
    const { MatSnackBar } = await import('@angular/material/snack-bar');
    this.injector.get(MatSnackBar).open(message, action, config);
  }
}
