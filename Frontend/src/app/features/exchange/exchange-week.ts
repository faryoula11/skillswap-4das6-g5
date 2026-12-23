import { Component, computed, input } from '@angular/core';
import { weekOf } from './exchange.models';

/** Semaine de la séance, avec son jour mis en avant. Décoratif : la date complète est toujours écrite à côté. */
@Component({
  selector: 'app-exchange-week',
  host: { 'aria-hidden': 'true' },
  template: `
    <strong>{{ week().month }}</strong>
    <div class="days">
      @for (day of week().days; track $index) {
        <div [class.selected]="day.selected"><span>{{ day.weekday }}</span><b>{{ day.day }}</b></div>
      }
    </div>
  `,
  styles: `
    :host { display: grid; gap: var(--space-3); width: 100%; padding: var(--space-4) var(--space-3); color: var(--color-ink);
      background: var(--color-surface); border-radius: var(--radius-button); }
    strong { padding-inline: var(--space-1); font-size: .91rem; }
    strong::first-letter { text-transform: uppercase; }
    .days { display: grid; grid-template-columns: repeat(7, minmax(0, 1fr)); text-align: center; }
    .days div { display: grid; gap: var(--space-1); padding: var(--space-2) 0; border-radius: var(--radius-small); }
    span { color: var(--color-muted); font-size: .75rem; font-weight: 650; }
    b { font-family: var(--font-heading); font-size: 1rem; }
    .selected, .selected span { color: var(--color-ink); background: var(--color-lime); }
  `,
})
export class ExchangeWeek {
  readonly date = input.required<string>();
  readonly week = computed(() => weekOf(this.date()));
}
