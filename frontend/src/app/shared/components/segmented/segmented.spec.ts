import { ChangeDetectionStrategy, Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Segmented, SegmentOption } from './segmented';

@Component({
  imports: [Segmented],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<app-segmented [options]="options" [(value)]="value" ariaLabel="Vista" />`,
})
class Host {
  readonly options: SegmentOption<string>[] = [
    { value: 'a', label: 'A', testId: 'opt-a' },
    { value: 'b', label: 'B', wideLabel: ' (más)' },
    { value: 'c', label: 'C' },
  ];
  readonly value = signal('a');
}

describe('Segmented', () => {
  function render() {
    const fixture = TestBed.createComponent(Host);
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    const buttons = () => Array.from(el.querySelectorAll<HTMLButtonElement>('button'));
    return { fixture, el, buttons };
  }

  it('is a radio group with one checked, focusable option', () => {
    const { el, buttons } = render();
    expect(el.querySelector('app-segmented')?.getAttribute('role')).toBe('radiogroup');
    expect(el.querySelector('app-segmented')?.getAttribute('aria-label')).toBe('Vista');
    expect(buttons().map((b) => b.getAttribute('aria-checked'))).toEqual(['true', 'false', 'false']);
    expect(buttons().map((b) => b.tabIndex)).toEqual([0, -1, -1]);
    expect(buttons()[0].dataset['testid']).toBe('opt-a');
  });

  it('selects on click', () => {
    const { fixture, buttons } = render();
    buttons()[2].click();
    fixture.detectChanges();
    expect(fixture.componentInstance.value()).toBe('c');
    expect(buttons()[2].getAttribute('aria-checked')).toBe('true');
  });

  it('moves with arrow keys, wrapping, and Home/End', () => {
    const { fixture, el } = render();
    const group = el.querySelector('app-segmented') as HTMLElement;
    const press = (key: string) => {
      group.dispatchEvent(new KeyboardEvent('keydown', { key, bubbles: true }));
      fixture.detectChanges();
      return fixture.componentInstance.value();
    };
    expect(press('ArrowLeft')).toBe('c');
    expect(press('ArrowRight')).toBe('a');
    expect(press('End')).toBe('c');
    expect(press('Home')).toBe('a');
    expect(press('Enter')).toBe('a');
  });
});
