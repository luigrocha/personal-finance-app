import { someAssets } from '../../../testing/fixtures';
import { assetTotals, sortAssets } from '../utils/assets';
import { formatMoneyWhole } from '../utils/format';
import { CategoryLabelPipe } from './category-label.pipe';
import { ConvertPipe } from './convert.pipe';
import { DualMoneyPipe } from './dual-money.pipe';
import { MoneyPipe } from './money.pipe';

describe('MoneyPipe', () => {
  const pipe = new MoneyPipe();

  it('formats BRL with Brazilian separators', () => {
    expect(pipe.transform(1234.5)).toBe('R$ 1.234,50');
    expect(pipe.transform(-750.40)).toBe('-R$ 750,40');
  });

  it('formats USD', () => {
    expect(pipe.transform(20, 'USD')).toBe('US$ 20,00');
  });

  it('renders a dash for missing values', () => {
    expect(pipe.transform(null)).toBe('—');
    expect(pipe.transform(undefined)).toBe('—');
  });

  it('supports compact notation for chart axes', () => {
    expect(pipe.transform(7200, 'BRL', true)).toBe('R$ 7,2 mil');
  });
});

describe('DualMoneyPipe', () => {
  const pipe = new DualMoneyPipe();

  it('shows BRL and the USD equivalent', () => {
    expect(pipe.transform(5050, 5.05)).toBe('R$ 5.050,00 · ≈ US$ 1.000,00');
  });

  it('can return only the USD part', () => {
    expect(pipe.transform(505, 5.05, 'usd')).toBe('≈ US$ 100,00');
  });

  it('handles a missing exchange rate', () => {
    expect(pipe.transform(100, 0, 'usd')).toBe('—');
  });
});

describe('CategoryLabelPipe', () => {
  const pipe = new CategoryLabelPipe();

  it('translates categories to Spanish', () => {
    expect(pipe.transform('ONLINE_SHOPPING')).toBe('Compras online');
    expect(pipe.transform('GROCERIES')).toBe('Supermercado');
    expect(pipe.transform('FEES_INTEREST')).toBe('Intereses y tarifas');
  });

  it('returns an icon name', () => {
    expect(pipe.transform('GROCERIES', 'icon')).toBe('local_grocery_store');
  });

  it('is tolerant to unknown or empty input', () => {
    expect(pipe.transform('NEW_THING')).toBe('NEW_THING');
    expect(pipe.transform(null)).toBe('');
  });
});

describe('ConvertPipe', () => {
  const pipe = new ConvertPipe();

  it('converts between BRL and USD', () => {
    expect(pipe.transform(100, 'USD', 'BRL', 5.05)).toBe('R$ 505,00');
    expect(pipe.transform(505, 'BRL', 'USD', 5.05)).toBe('US$ 100,00');
    expect(pipe.transform(-400, 'USD', 'USD', null)).toBe('-US$ 400,00');
  });

  it('renders a dash without a rate or value', () => {
    expect(pipe.transform(100, 'USD', 'BRL', null)).toBe('—');
    expect(pipe.transform(null, 'BRL', 'USD', 5)).toBe('—');
  });
});

describe('formatMoneyWhole', () => {
  it('rounds and uses a true minus sign', () => {
    expect(formatMoneyWhole(-2048.4)).toBe('−R$ 2.048');
    expect(formatMoneyWhole(1999.6, 'USD')).toBe('US$ 2.000');
    expect(formatMoneyWhole(null)).toBe('—');
  });
});

describe('assetTotals', () => {
  it('sums net worth, liquid assets and debts in BRL', () => {
    expect(assetTotals(someAssets(), 5)).toEqual({ netWorth: 23000, liquid: 25000, debts: -2000 });
  });

  it('sorts assets before debts', () => {
    expect(sortAssets(someAssets()).map((a) => a.id)).toEqual([1, 2, 3]);
    expect(sortAssets([...someAssets()].reverse()).at(-1)?.id).toBe(3);
  });
});
