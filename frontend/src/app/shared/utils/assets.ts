import { Asset } from '../../core/models';
import { convertAmount } from './format';

export interface AssetTotals {
  /** Sum of all assets and debts in BRL. */
  netWorth: number;
  /** Assets with HIGH liquidity, in BRL. */
  liquid: number;
  /** Sum of debts in BRL (negative or 0). */
  debts: number;
}

export const isDebt = (a: Pick<Asset, 'type' | 'value'>): boolean => a.type === 'DEBT' || a.value < 0;

const round2 = (n: number) => Math.round(n * 100) / 100;

/** Net worth, liquid assets and debts in BRL; NaN when a USD item has no rate. */
export function assetTotals(assets: Asset[], fxUsd: number | null | undefined): AssetTotals {
  let netWorth = 0;
  let liquid = 0;
  let debts = 0;
  for (const a of assets) {
    const brl = convertAmount(a.value, a.currency, 'BRL', fxUsd);
    netWorth += brl;
    if (a.liquidity === 'HIGH' && a.value > 0) liquid += brl;
    if (isDebt(a)) debts += brl;
  }
  return { netWorth: round2(netWorth), liquid: round2(liquid), debts: round2(debts) };
}

/** Assets first (largest first), then debts (largest first). */
export function sortAssets(assets: Asset[]): Asset[] {
  return [...assets].sort((a, b) => Number(isDebt(a)) - Number(isDebt(b)) || Math.abs(b.value) - Math.abs(a.value));
}
