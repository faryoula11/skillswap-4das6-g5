import { Component, computed, input } from '@angular/core';
import { ExchangeIcon, IconName } from './exchange-icon';

/** États chargement, vide et erreur, identiques dans toute la feature. Les boutons sont projetés. */
@Component({
  selector: 'app-exchange-state',
  imports: [ExchangeIcon],
  template: `
    @if (kind() === 'loading') {
      <p role="status">{{ heading() }}</p>
      @for (row of blocks(); track $index) { <div class="skeleton" aria-hidden="true"></div> }
    } @else {
      <div class="state" [class.card]="!inline()" [attr.role]="kind() === 'error' ? 'alert' : 'status'">
        <app-exchange-icon class="icon" [class.error]="kind() === 'error'" [name]="kind() === 'error' ? 'alert' : icon()" />
        <div class="text">
          <h3>{{ heading() }}</h3>
          @if (message()) { <p>{{ message() }}</p> }
        </div>
        <ng-content />
      </div>
    }
  `,
  styles: `
    :host { display: grid; gap: var(--space-3); width: 100%; }
    h3, p { margin: 0; line-height: 1.5; overflow-wrap: anywhere; }
    h3 { font-size: 1.15rem; letter-spacing: -.03em; line-height: 1.3; }
    p { color: var(--color-muted); font-size: .91rem; }
    .state { display: flex; flex-wrap: wrap; align-items: center; gap: var(--space-4); }
    .text { display: grid; flex: 1 1 200px; gap: var(--space-1); }
    .icon { width: 48px; height: 48px; color: var(--color-primary); background: var(--color-lavender); border-radius: var(--radius-button); }
    .icon.error { color: var(--color-danger); background: var(--color-peach); }
    .skeleton { height: 92px; background: var(--color-border); border-radius: var(--radius-card); animation: pulse 1.4s ease-in-out infinite alternate; }
    @keyframes pulse { from { opacity: .7; } to { opacity: .35; } }
    @media (prefers-reduced-motion: reduce) { .skeleton { opacity: .4; } }
  `,
})
export class ExchangeState {
  readonly kind = input.required<'loading' | 'empty' | 'error'>();
  readonly heading = input.required<string>();
  readonly message = input('');
  readonly icon = input<IconName>('exchange');
  /** Nombre de blocs affichés pendant le chargement. */
  readonly rows = input(3);
  readonly blocks = computed(() => Array<null>(this.rows()).fill(null));
  /** Sans cadre, à l'intérieur d'une carte. */
  readonly inline = input(false);
}
