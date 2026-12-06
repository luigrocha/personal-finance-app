import { Trip } from '../../core/models';
import { formatMoney } from '../../shared/utils/format';

const fmt = new Intl.DateTimeFormat('es', { day: '2-digit', month: 'short' });
export const shortDay = (iso: string) => fmt.format(new Date(`${iso}T12:00:00`)).replace('.', '');

/** "Día 6 de 30 · lo esperado es 20% del tope" / "Empieza el 16 dic" / "Terminó el 14 ene". */
export function tripStatusLine(t: Trip): string {
  if (t.status === 'UPCOMING') return $localize`:@@trips.upcoming:Empieza el ${shortDay(t.startDate)}:date: · ${t.totalDays}:days: días`;
  if (t.status === 'FINISHED') return $localize`:@@trips.finished:Terminó el ${shortDay(t.endDate)}:date:`;
  const pct = Math.round(t.expectedShare * 100);
  return $localize`:@@trips.ongoing:Día ${t.day}:day: de ${t.totalDays}:days: · a este ritmo deberías llevar ${pct}:pct:% del tope`;
}

/** "Llevas US$ 240 de US$ 1.200 · quedan US$ 960 (≈ R$ 4.800)". */
export function tripSpentLine(t: Trip, fxUsd: number | null): string {
  const spent = formatMoney(t.spent, t.currency);
  const limit = formatMoney(t.limit, t.currency);
  const remaining = formatMoney(t.remaining, t.currency);
  const other =
    t.currency === 'USD'
      ? ` (≈ ${formatMoney(t.remaining * (fxUsd ?? t.baseLimit / (t.limit || 1)))})`
      : fxUsd
        ? ` (≈ ${formatMoney(t.remaining / fxUsd, 'USD')})`
        : '';
  return t.remaining >= 0
    ? $localize`:@@trips.spent:Llevas ${spent}:spent: de ${limit}:limit: · quedan ${remaining}:remaining:${other}:other:`
    : $localize`:@@trips.spentOver:Llevas ${spent}:spent: de ${limit}:limit: · te pasaste por ${formatMoney(-t.remaining, t.currency)}:over:`;
}

/** Today if it falls inside the trip, else the closest end. */
export function defaultExpenseDate(t: Trip, today: string): string {
  if (today < t.startDate) return t.startDate;
  if (today > t.endDate) return t.endDate;
  return today;
}
