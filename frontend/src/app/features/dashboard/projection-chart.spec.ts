import { ComponentRef } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Projection } from '../../core/models';
import { ProjectionChart } from './projection-chart';

const P: Projection = {
  start: '2026-12-06', days: 3, currency: 'BRL', fxUsd: 5, startBalance: 1000, endBalance: 2500, includesAssets: true,
  lowest: { date: '2026-12-07', balance: -300 }, firstNegative: '2026-12-07',
  points: [
    { date: '2026-12-06', balance: 1000 },
    { date: '2026-12-07', balance: -300 },
    { date: '2026-12-08', balance: 2500 },
  ],
  events: [
    { date: '2026-12-07', scheduledPaymentId: 1, name: 'Aluguel', type: 'RENT', currency: 'BRL', amountOriginal: 1300, amountBase: -1300, overdue: false },
  ],
};

describe('ProjectionChart', () => {
  let fixture: ComponentFixture<ProjectionChart>;
  let el: HTMLElement;

  beforeEach(() => {
    fixture = TestBed.createComponent(ProjectionChart);
    const ref: ComponentRef<ProjectionChart> = fixture.componentRef;
    ref.setInput('data', P);
    ref.setInput('label', 'Tu saldo queda en negativo');
    fixture.detectChanges();
    el = fixture.nativeElement;
  });

  const key = (k: string) => {
    el.dispatchEvent(new KeyboardEvent('keydown', { key: k }));
    fixture.detectChanges();
  };

  it('draws a step line, a zero line when the balance goes negative, and a named group', () => {
    expect(el.getAttribute('role')).toBe('group');
    expect(el.getAttribute('aria-label')).toBe('Tu saldo queda en negativo');
    expect(el.querySelector('path.line')?.getAttribute('d')).toMatch(/^M0 [\d.]+H500V[\d.]+H1000V[\d.]+$/);
    expect(el.querySelector('line.zero')).not.toBeNull();
    expect(el.querySelector('.dot.lowest.negative')).not.toBeNull();
    expect(el.querySelectorAll('.y-label').length).toBe(3);
  });

  it('shows the day under the keyboard focus with its movements', () => {
    key('ArrowRight');
    key('ArrowRight');
    let tip = el.querySelector('.tip')?.textContent ?? '';
    expect(tip).toContain('8 dic');
    key('ArrowLeft');
    tip = el.querySelector('.tip')?.textContent ?? '';
    expect(tip).toContain('7 dic');
    expect(tip).toContain('-R$ 300,00');
    expect(tip).toContain('Aluguel');
    key('Escape');
    expect(el.querySelector('.tip')).toBeNull();
  });

  it('has no zero line when the balance stays positive', () => {
    fixture.componentRef.setInput('data', { ...P, lowest: { date: '2026-12-06', balance: 1000 }, firstNegative: null,
      points: P.points.map((p) => ({ ...p, balance: Math.abs(p.balance) })) });
    fixture.detectChanges();
    expect(el.querySelector('line.zero')).toBeNull();
  });
});
