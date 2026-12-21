import { Component, computed, input } from '@angular/core';

const PATHS = {
  alert: 'M12 4 2.8 20h18.4zM12 10v4M12 17v.01',
  award: 'M12 3a6 6 0 1 0 0 12 6 6 0 0 0 0-12M8.5 14.5 7 21l5-3 5 3-1.5-6.5',
  calendar: 'M5 5h14a1 1 0 0 1 1 1v13a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1M4 10h16M8 3v4M16 3v4',
  check: 'M5 12.5l4.5 4.5L19 7.5',
  clock: 'M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18M12 7v5l3 2',
  exchange: 'M4 8h15l-4-4M20 16H5l4 4',
  received: 'M18 6 6 18M6 9v9h9',
  search: 'M11 4a7 7 0 1 0 0 14 7 7 0 0 0 0-14M16 16l4.5 4.5',
  sent: 'M6 18 18 6M9 6h9v9',
  user: 'M12 4a4 4 0 1 0 0 8 4 4 0 0 0 0-8M4.5 20a7.5 7.5 0 0 1 15 0',
};
export type IconName = keyof typeof PATHS;

/** Icône décorative, dans le même trait que celles de la navbar ; le texte voisin porte toujours le sens. */
@Component({
  selector: 'app-exchange-icon',
  host: { 'aria-hidden': 'true' },
  template: `
    <svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="2.2"
      stroke-linecap="round" stroke-linejoin="round"><path [attr.d]="path()" /></svg>
  `,
  styles: `:host { display: inline-grid; flex: none; place-items: center; }`,
})
export class ExchangeIcon {
  readonly name = input.required<IconName>();
  readonly path = computed(() => PATHS[this.name()]);
}
