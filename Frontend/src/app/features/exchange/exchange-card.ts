import { Component, input, output } from '@angular/core';
import { ExchangeIcon } from './exchange-icon';
import { ExchangePartner } from './exchange-partner';
import { Direction, EXCHANGE_STATUS, Exchange, Partner, formatDate } from './exchange.models';

/** Carte d'un échange, commune à Mes demandes et à l'Historique. Détails et actions sont projetés dessous. */
@Component({
  selector: 'app-exchange-card',
  imports: [ExchangeIcon, ExchangePartner],
  template: `
    <article class="card exchange" [class.open]="open()">
      <div class="summary">
        <app-exchange-icon class="icon" [name]="direction() ?? 'exchange'" />
        <div class="title">
          <h3>{{ skillName() }}</h3>
          <app-exchange-partner [partner]="partner()" />
          <p>
            @switch (direction()) {
              @case ('received') { Demande reçue · Tu enseignes }
              @case ('sent') { Demande envoyée · Tu apprends }
            }
            @if (exchange().createdAt; as date) { · <span class="date">{{ formatDate(date) }}</span> }
          </p>
        </div>
        <span class="badge {{ statuses[exchange().status].badge }}">{{ statuses[exchange().status].label }}</span>
        <button class="button button-secondary" type="button" [attr.aria-expanded]="open()"
          [attr.aria-label]="(open() ? 'Masquer les détails : ' : 'Voir les détails : ') + skillName()"
          (click)="toggled.emit()">{{ open() ? 'Masquer les détails' : 'Voir les détails' }}</button>
      </div>
      <ng-content />
    </article>
  `,
  styles: `
    .exchange { display: grid; gap: var(--space-4); }
    .exchange.open { border-color: var(--color-primary); }
    .summary { display: flex; align-items: center; gap: var(--space-4); }
    .icon { width: 48px; height: 48px; color: var(--color-primary); background: var(--color-lavender); border-radius: var(--radius-button); }
    .title { flex: 1; min-width: 0; }
    h3 { margin: 0; font-size: 1.3rem; line-height: 1.25; letter-spacing: -.04em; overflow-wrap: anywhere; }
    p { margin: var(--space-1) 0 0; color: var(--color-muted); font-size: .91rem; line-height: 1.5; }
    app-exchange-partner { margin-top: var(--space-2); font-size: .95rem; }
    .date { white-space: nowrap; }
    @media (max-width: 640px) {
      .exchange { padding: var(--space-4); }
      .summary { flex-wrap: wrap; gap: var(--space-3); }
      .icon { align-self: start; width: 40px; height: 40px; border-radius: var(--radius-small); }
      .title { flex-basis: calc(100% - 52px); }
      .summary .button { margin-left: auto; }
    }
  `,
})
export class ExchangeCard {
  readonly exchange = input.required<Exchange>();
  readonly direction = input.required<Direction | null>();
  readonly partner = input.required<Partner>();
  readonly skillName = input.required<string>();
  readonly open = input(false);
  readonly toggled = output<void>();

  readonly statuses = EXCHANGE_STATUS;
  readonly formatDate = formatDate;
}
