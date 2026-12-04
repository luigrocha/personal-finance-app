import { CategoryLabelPipe } from './category-label.pipe';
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
    expect(pipe.transform(5050, 5.05)).toBe('R$ 5.050,00 · US$ 1.000,00');
  });

  it('can return only the USD part', () => {
    expect(pipe.transform(505, 5.05, 'usd')).toBe('US$ 100,00');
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
