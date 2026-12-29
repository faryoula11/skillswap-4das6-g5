import { Component, ElementRef, computed, input, output, viewChild } from '@angular/core';
import { ExchangeIcon } from './exchange-icon';
import { Direction, Exchange, ExchangeAction, ExchangeStatus, TrainingSession } from './exchange.models';

/**
 * Actions proposées à l'utilisateur ; le backend reste seul juge.
 * `sessions` vaut `undefined` ou `null` tant que les séances n'ont pas pu être vérifiées.
 */
export function availableActions(
  exchange: Exchange,
  direction: Direction | null,
  sessions: readonly TrainingSession[] | null | undefined,
): readonly ExchangeAction[] {
  if (!direction) return [];
  if (exchange.status === 'PENDING') return direction === 'received' ? ['accept', 'reject'] : ['cancel'];
  if (exchange.status === 'ACCEPTED' && sessions && canCancelSessions(sessions)) return ['cancel'];
  return [];
}

/** Même règle que le backend : une séance qui n'est plus « programmée » bloque l'annulation. */
export function canCancelSessions(sessions: readonly TrainingSession[]): boolean {
  return sessions.every(session => session.status === 'SCHEDULED');
}

const LABELS: Record<ExchangeAction, string> = { accept: 'Accepter', reject: 'Refuser', cancel: "Annuler l'échange" };

function confirmation(action: ExchangeAction, status: ExchangeStatus): { question: string; effect: string; confirm: string } {
  switch (action) {
    case 'accept':
      return {
        question: 'Accepter cette demande ?',
        effect: "Les crédits de l'apprenant seront réservés pour cet échange.",
        confirm: 'Oui, accepter',
      };
    case 'reject':
      return { question: 'Refuser cette demande ?', effect: 'Ce choix est définitif.', confirm: 'Oui, refuser' };
    case 'cancel':
      return {
        question: 'Annuler cet échange ?',
        effect: status === 'ACCEPTED'
          ? "Ce choix est définitif. Toute séance programmée sera annulée et les crédits réservés seront rendus à l'apprenant."
          : 'Ce choix est définitif.',
        confirm: "Oui, annuler l'échange",
      };
  }
}

/** Boutons d'action d'un échange, avec confirmation. L'appel au backend est fait par la page. */
@Component({
  selector: 'app-exchange-actions',
  imports: [ExchangeIcon],
  template: `
    <div #panel class="panel" [class.confirming]="prompt()" [class.destructive]="prompt() && choice() !== 'accept'" role="group" tabindex="-1" [attr.aria-label]="(prompt()?.question ?? 'Actions : ') + ' ' + skillName()">
      @if (prompt(); as prompt) {
        <app-exchange-icon class="icon" [name]="choice() === 'accept' ? 'check' : 'alert'" />
        <p><strong>{{ prompt.question }}</strong>{{ prompt.effect }}</p>
        <button class="button button-primary confirm" type="button" [disabled]="running()" (click)="confirmed.emit()">
          {{ running() ? 'Envoi en cours…' : prompt.confirm }}
        </button>
        <button class="button button-secondary" type="button" [disabled]="running()" (click)="select(null)">Retour</button>
      } @else {
        @if (exchange().status === 'ACCEPTED') { <h4>Gérer l'échange</h4> }
        @for (action of actions(); track action) {
          <button class="button" type="button" [class.button-primary]="action === 'accept'" [class.button-secondary]="action !== 'accept'"
            [disabled]="running()" (click)="select(action)">{{ labels[action] }}</button>
        }
      }
    </div>
  `,
  styles: `
    .panel { display: flex; flex-wrap: wrap; align-items: center; gap: var(--space-3);
      padding-top: var(--space-4); border-top: 1px solid var(--color-border); border-radius: 2px;
      scroll-margin-block: var(--navbar-offset, 96px) var(--space-5); }
    .confirming { padding: var(--space-4); background: var(--color-background); border: 1px solid var(--color-border); border-radius: var(--radius-button); }
    .destructive { border-color: var(--color-danger); }
    .icon { align-self: start; width: 40px; height: 40px; color: var(--color-primary); background: var(--color-lavender); border-radius: var(--radius-small); }
    .destructive .icon { color: var(--color-danger); background: var(--color-peach); }
    .destructive .confirm:not(:disabled) { background: var(--color-danger); }
    .destructive .confirm:not(:disabled):hover { background: color-mix(in srgb, var(--color-danger), black 20%); }
    p { flex: 1 1 calc(100% - 52px); min-width: 0; margin: 0; line-height: 1.5; }
    strong { display: block; }
    @media (max-width: 640px) { .confirming .button { flex: 1 1 100%; } }
    h4 { flex: 1; margin: 0; }
  `,
})
export class ExchangeActions {
  readonly exchange = input.required<Exchange>();
  readonly skillName = input.required<string>();
  readonly actions = input.required<readonly ExchangeAction[]>();
  /** Action en attente de confirmation pour cet échange. */
  readonly choice = input<ExchangeAction | null>(null);
  readonly running = input(false);

  readonly choiceChange = output<ExchangeAction | null>();
  readonly confirmed = output<void>();

  readonly labels = LABELS;
  readonly prompt = computed(() => {
    const choice = this.choice();
    return choice && this.actions().includes(choice) ? confirmation(choice, this.exchange().status) : null;
  });
  private readonly panel = viewChild.required<ElementRef<HTMLElement>>('panel');

  select(action: ExchangeAction | null): void {
    this.choiceChange.emit(action);
    // Le bouton cliqué disparaît : le focus reste dans le groupe pour le clavier et les lecteurs d'écran.
    this.panel().nativeElement.focus();
  }
}
