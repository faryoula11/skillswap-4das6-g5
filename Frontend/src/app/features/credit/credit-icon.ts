import { Component, computed, input } from '@angular/core';

const PATHS = {
  alert: 'M12 4 2.8 20h18.4zM12 10v4M12 17v.01',
  arrowDown: 'M12 5v14M6 13l6 6 6-6',
  arrowUp: 'M12 19V5M6 11l6-6 6 6',
  check: 'M5 12.5l4.5 4.5L19 7.5',
  clock: 'M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18M12 7v5l3 2',
  lock: 'M6 11h12v9H6zM8 11V7a4 4 0 1 1 8 0v4',
  search: 'M11 4a7 7 0 1 0 0 14 7 7 0 0 0 0-14M16 16l4.5 4.5',
  shield: 'M12 3l7 3v6c0 4.5-3 7.5-7 9-4-1.5-7-4.5-7-9V6z',
  spark: 'M12 3v4M12 17v4M3 12h4M17 12h4M5.6 5.6l2.8 2.8M15.6 15.6l2.8 2.8M18.4 5.6l-2.8 2.8M8.4 15.6l-2.8 2.8',
  wallet: 'M3 7a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2zM16 12h5',
};
export type CreditIconName = keyof typeof PATHS;

/** Icône décorative dans le style filaire Creative Studio. */
@Component({
  selector: 'app-credit-icon',
  host: { 'aria-hidden': 'true' },
  template: `
    <svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="2.2"
      stroke-linecap="round" stroke-linejoin="round"><path [attr.d]="path()" /></svg>
  `,
  styles: `:host { display: inline-grid; flex: none; place-items: center; }`,
})
export class CreditIcon {
  readonly name = input.required<CreditIconName>();
  readonly path = computed(() => PATHS[this.name()]);
}
