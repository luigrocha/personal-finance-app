import { NavItem } from '../../nav-items';

/** Keys typed into these elements are text, not shortcuts. */
export function isTypingTarget(target: EventTarget | null): boolean {
  if (!(target instanceof HTMLElement)) return false;
  const tag = target.tagName;
  return tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT' || target.isContentEditable || !!target.closest('[role="listbox"], .mat-mdc-select-panel');
}

/**
 * Two-key navigation ("g" then a letter, like GitHub or Gmail) and "?" for help.
 * Returns the path to open, 'help', or null; `pending` is the state between the two keys.
 */
export class ShortcutReader {
  private waitingSince: number | null = null;

  constructor(
    private readonly items: readonly NavItem[],
    private readonly windowMs = 1500,
  ) {}

  read(event: Pick<KeyboardEvent, 'key' | 'ctrlKey' | 'metaKey' | 'altKey' | 'target'>, now = Date.now()): string | 'help' | null {
    if (event.ctrlKey || event.metaKey || event.altKey || isTypingTarget(event.target)) return null;
    const key = event.key.toLowerCase();
    if (this.waitingSince !== null && now - this.waitingSince <= this.windowMs) {
      this.waitingSince = null;
      return this.items.find((i) => i.key === key)?.path ?? null;
    }
    this.waitingSince = null;
    if (event.key === '?') return 'help';
    if (key === 'g') this.waitingSince = now;
    return null;
  }
}
