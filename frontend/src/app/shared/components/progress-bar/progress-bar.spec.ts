import { TestBed } from '@angular/core/testing';
import { ProgressBar } from './progress-bar';

describe('ProgressBar', () => {
  function render(value: number, marker: number | null) {
    const fixture = TestBed.createComponent(ProgressBar);
    fixture.componentRef.setInput('value', value);
    fixture.componentRef.setInput('marker', marker);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  it('is ok when spending is behind the expected pace', () => {
    const el = render(0.3, 0.5);
    expect(el.dataset['status']).toBe('ok');
    expect(el.getAttribute('aria-valuenow')).toBe('30');
    expect((el.querySelector('.marker') as HTMLElement).style.left).toBe('50%');
  });

  it('turns red when ahead of pace', () => {
    expect(render(0.6, 0.5).dataset['status']).toBe('over-pace');
  });

  it('flags over-limit and caps the fill at 100%', () => {
    const el = render(6.86, 0.13);
    expect(el.dataset['status']).toBe('over-limit');
    expect((el.querySelector('.fill') as HTMLElement).style.width).toBe('100%');
  });

  it('hides the marker when not provided', () => {
    expect(render(0.2, null).querySelector('.marker')).toBeNull();
  });
});
