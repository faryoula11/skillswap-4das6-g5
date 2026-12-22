import { Component, DestroyRef, computed, inject, input, signal } from '@angular/core';
import { TrainingSession, countdown } from './exchange.models';

/** Temps restant avant la séance, relu chaque seconde. N'agit jamais sur la séance elle-même. */
@Component({
  selector: 'app-exchange-countdown',
  template: `
    @let current = state();
    @switch (current.phase) {
      @case ('before') {
        <div class="units" role="timer" [attr.aria-label]="'Début dans ' + current.spoken">
          @for (unit of current.units; track unit.label) {
            <span aria-hidden="true"><b>{{ unit.value }}</b>{{ unit.label }}</span>
          }
        </div>
      }
      @case ('now') { <p class="now" role="status">C'est l'heure de ta séance</p> }
    }
  `,
  styles: `
    :host { display: block; }
    :host:empty { display: none; }
    .units { display: flex; flex-wrap: wrap; gap: var(--space-2); }
    span { display: grid; justify-items: center; min-width: 52px; padding: var(--space-2) var(--space-2) 6px;
      color: var(--color-lavender); font-size: .72rem; font-weight: 650; background: rgba(255, 255, 255, .14);
      border-radius: var(--radius-small); }
    b { color: white; font-family: var(--font-heading); font-size: 1.25rem; line-height: 1.1; font-variant-numeric: tabular-nums; }
    .now { display: inline-block; margin: 0; padding: var(--space-2) var(--space-3); color: var(--color-ink);
      background: var(--color-lime); border-radius: var(--radius-small); font-weight: 750; }
  `,
})
export class ExchangeCountdown {
  readonly session = input.required<TrainingSession>();
  private readonly now = signal(Date.now());
  readonly state = computed(() => countdown(this.session(), this.now()));

  constructor() {
    const timer = setInterval(() => this.now.set(Date.now()), 1000);
    inject(DestroyRef).onDestroy(() => clearInterval(timer));
  }
}
