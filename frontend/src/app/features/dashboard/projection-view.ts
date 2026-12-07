import { Projection, ProjectionEvent } from '../../core/models';
import { formatMoney } from '../../shared/utils/format';

const dayMonth = new Intl.DateTimeFormat('es', { day: '2-digit', month: 'short' });

export function shortDate(iso: string): string {
  return dayMonth.format(new Date(`${iso}T12:00:00`)).replace('.', '');
}

/** "Tu saldo baja a R$ 1.234 el 15 dic y termina en R$ 5.678 en 90 días." */
export function projectionSentence(p: Projection): string {
  const lowest = formatMoney(p.lowest.balance);
  const when = shortDate(p.lowest.date);
  const end = formatMoney(p.endBalance);
  if (p.firstNegative) {
    const neg = shortDate(p.firstNegative);
    return $localize`:@@proj.negative:Atención: tu saldo queda en negativo el ${neg}:date: y llega a ${lowest}:lowest: el ${when}:when:. En ${p.days}:days: días termina en ${end}:end:.`;
  }
  return $localize`:@@proj.sentence:Tu punto más bajo será ${lowest}:lowest: el ${when}:when:. En ${p.days}:days: días terminas con ${end}:end:.`;
}

/** Next few events from today (overdue first), for the list under the chart. */
export function upcomingEvents(p: Projection, max = 5): ProjectionEvent[] {
  return p.events.slice(0, max);
}
