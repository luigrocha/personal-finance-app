import { Pipe, PipeTransform } from '@angular/core';
import { CurrencyCode } from '../../core/models';
import { convertAmount, formatMoney } from '../utils/format';

/**
 * Converts and formats an amount in the target currency:
 * `100 | convert:'USD':'BRL':5.05` → `R$ 505,00`.
 */
@Pipe({ name: 'convert' })
export class ConvertPipe implements PipeTransform {
  transform(
    value: number | null | undefined,
    from: CurrencyCode,
    to: CurrencyCode,
    fxUsd: number | null | undefined,
  ): string {
    return value == null ? '—' : formatMoney(convertAmount(value, from, to, fxUsd), to);
  }
}
