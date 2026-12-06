import { Goal } from '../../core/models';
import { formatMoney } from '../../shared/utils/format';

/** One-line status under a goal's bar, e.g. "Faltan R$ 1.050 · R$ 263/mes hasta abr 2027". */
export function goalStatusLine(g: Goal): string {
  if (g.remaining <= 0) {
    return $localize`:@@goals.done:Meta cumplida`;
  }
  const remaining = formatMoney(g.remaining, g.currency);
  if (g.monthlyNeeded != null && g.targetDate) {
    const when = new Date(`${g.targetDate}T12:00:00`).toLocaleDateString('es', { month: 'short', year: 'numeric' });
    const monthly = formatMoney(g.monthlyNeeded, g.currency);
    return $localize`:@@goals.statusDated:Faltan ${remaining}:remaining: · ${monthly}:monthly:/mes hasta ${when}:when:`;
  }
  return $localize`:@@goals.statusOpen:Faltan ${remaining}:remaining:`;
}

/** Where the progress comes from, in words. */
export function goalSourceLine(g: Goal): string {
  switch (g.savedSource) {
    case 'ASSET':
      return $localize`:@@goals.srcAsset:Sigue el valor de "${g.assetName}:asset:"`;
    case 'LIQUID_ASSETS':
      return $localize`:@@goals.srcLiquid:Usa todo tu dinero de liquidez alta`;
    default:
      return $localize`:@@goals.srcManual:Aportes registrados a mano`;
  }
}

/** Sum of the suggested monthly contributions, in BRL. */
export function monthlyPlanBrl(goals: Goal[], fxUsd: number | null): number {
  return goals.reduce((sum, g) => {
    if (g.monthlyNeeded == null) return sum;
    const brl = g.currency === 'USD' ? (fxUsd ? g.monthlyNeeded * fxUsd : 0) : g.monthlyNeeded;
    return sum + brl;
  }, 0);
}
