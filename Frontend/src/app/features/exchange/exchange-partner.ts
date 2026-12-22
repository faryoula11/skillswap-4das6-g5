import { Component, computed, input } from '@angular/core';
import { ExchangeIcon } from './exchange-icon';
import { Partner } from './exchange.models';

/** Avatar et nom du partenaire. Nom inconnu : silhouette et libellé neutre, sans initiales inventées. */
@Component({
  selector: 'app-exchange-partner',
  imports: [ExchangeIcon],
  template: `
    <span class="avatar" aria-hidden="true">
      @if (partner().name) { {{ partner().initials }} } @else { <app-exchange-icon name="user" /> }
    </span>
    <span class="name">{{ label() }}</span>
  `,
  styles: `
    :host { display: flex; align-items: center; gap: var(--space-2); min-width: 0; font-weight: 650; line-height: 1.4; }
    .avatar { flex: none; display: grid; place-items: center; width: 28px; height: 28px; border-radius: 50%;
      color: var(--color-ink); background: var(--color-lavender); font-size: .7rem; font-weight: 800; }
    .avatar app-exchange-icon { transform: scale(.7); }
    .name { min-width: 0; overflow-wrap: anywhere; }
  `,
})
export class ExchangePartner {
  readonly partner = input.required<Partner>();
  /** Texte affiché sans nom ; par défaut, le rôle du partenaire dans l'échange. */
  readonly fallback = input<string>();
  readonly label = computed(() => this.partner().name ?? this.fallback() ?? this.partner().role);
}
