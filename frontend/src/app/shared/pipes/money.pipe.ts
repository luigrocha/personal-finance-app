import { Pipe, PipeTransform } from '@angular/core';
import { CurrencyCode } from '../../core/models';
import { formatMoney } from '../utils/format';

/** `1234.5 | money` → `R$ 1.234,50`; `20 | money:'USD'` → `US$ 20,00`. */
@Pipe({ name: 'money' })
export class MoneyPipe implements PipeTransform {
  transform(value: number | null | undefined, currency: CurrencyCode = 'BRL', compact = false): string {
    return formatMoney(value, currency, compact);
  }
}
