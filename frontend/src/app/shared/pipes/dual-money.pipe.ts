import { Pipe, PipeTransform } from '@angular/core';
import { brlToUsd, formatMoney } from '../utils/format';

/**
 * Formats a BRL amount together with its USD equivalent:
 * `5050 | dualMoney:5.05` → `R$ 5.050,00 · ≈ US$ 1.000,00` ("≈": a conversion at today's rate, DESIGN.md principle 2).
 * Use `'usd'` as second argument to get only the secondary USD value.
 */
@Pipe({ name: 'dualMoney' })
export class DualMoneyPipe implements PipeTransform {
  transform(valueBrl: number | null | undefined, fxUsd: number | null | undefined, part: 'both' | 'usd' = 'both'): string {
    const usd = valueBrl == null || !fxUsd ? null : brlToUsd(valueBrl, fxUsd);
    const usdText = usd === null ? formatMoney(null, 'USD') : `≈ ${formatMoney(usd, 'USD')}`;
    return part === 'usd' ? usdText : `${formatMoney(valueBrl, 'BRL')} · ${usdText}`;
  }
}
