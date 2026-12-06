import { NAV_ITEMS } from '../../nav-items';
import { ShortcutReader, isTypingTarget } from './shortcuts';

const key = (k: string, extra: Partial<KeyboardEvent> = {}) => ({ key: k, ctrlKey: false, metaKey: false, altKey: false, target: document.body, ...extra });

describe('ShortcutReader', () => {
  it('navigates with "g" then a letter, within the time window', () => {
    const r = new ShortcutReader(NAV_ITEMS, 1500);
    expect(r.read(key('g'), 0)).toBeNull();
    expect(r.read(key('r'), 500)).toBe('/revisar');
    expect(r.read(key('g'), 1000)).toBeNull();
    expect(r.read(key('v'), 3000)).toBeNull(); // too late
    expect(r.read(key('d'), 3100)).toBeNull(); // "d" alone does nothing
  });

  it('opens help with "?" and ignores modifiers and typing', () => {
    const r = new ShortcutReader(NAV_ITEMS);
    expect(r.read(key('?'))).toBe('help');
    expect(r.read(key('g', { ctrlKey: true }))).toBeNull();
    const input = document.createElement('input');
    expect(isTypingTarget(input)).toBe(true);
    expect(r.read(key('?', { target: input }))).toBeNull();
  });

  it('every section has a unique shortcut letter', () => {
    const keys = NAV_ITEMS.map((i) => i.key);
    expect(new Set(keys).size).toBe(keys.length);
  });
});
