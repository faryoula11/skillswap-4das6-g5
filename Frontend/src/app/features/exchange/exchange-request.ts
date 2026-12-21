import { Component, DestroyRef, ElementRef, computed, effect, inject, input, linkedSignal, output, signal, untracked, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { finalize } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { Exchange, SKILL_LEVEL, SkillOffer, isRequestable } from './exchange.models';
import { ExchangeState } from './exchange-state';
import { ExchangeService, errorMessage, requestFailure } from './exchange.service';

/**
 * Création d'une demande d'échange, utilisable depuis n'importe quelle page connectée.
 *
 * Avec le choix de l'offre (Mes échanges) :
 *   <app-exchange-request (created)="…" (closed)="…" />
 * Pour une offre déjà choisie (Découvrir), la confirmation s'affiche directement :
 *   <app-exchange-request [offer]="offer" (created)="…" (closed)="…" />
 */
@Component({
  selector: 'app-exchange-request',
  imports: [ExchangeState],
  templateUrl: './exchange-request.html',
  styleUrl: './exchange-request.scss',
})
export class ExchangeRequest {
  private readonly api = inject(ExchangeService);
  private readonly auth = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);

  /** Offre déjà choisie ; sans elle, le composant affiche la liste des offres. */
  readonly offer = input<SkillOffer | null>(null);

  readonly created = output<Exchange>();
  readonly closed = output<void>();
  /** L'envoi a échoué sans certitude : la demande existe peut-être, les échanges sont à relire. */
  readonly outdated = output<void>();

  private readonly loaded = signal<readonly SkillOffer[]>([]);
  private nextPage = 0;
  readonly offers = computed(() => this.loaded().filter(offer => isRequestable(offer, this.auth.user()?.id)));
  readonly loading = signal(false);
  readonly loadError = signal<string | null>(null);
  readonly hasMore = signal(true);

  readonly selected = linkedSignal(() => this.offer());
  readonly own = computed(() => this.selected()?.userId === this.auth.user()?.id);
  readonly requestable = computed(() => {
    const offer = this.selected();
    return offer !== null && isRequestable(offer, this.auth.user()?.id);
  });
  readonly sending = signal(false);
  readonly sendError = signal<string | null>(null);

  readonly levels = SKILL_LEVEL;
  private readonly step = viewChild<ElementRef<HTMLElement>>('step');

  constructor() {
    effect(() => {
      if (!this.offer()) untracked(() => this.nextPage === 0 && this.loadMore());
    });
    // À chaque étape, le focus suit le contenu affiché.
    effect(() => this.step()?.nativeElement.focus());
  }

  loadMore(): void {
    if (this.loading() || !this.hasMore()) return;
    this.loading.set(true);
    this.loadError.set(null);
    this.loadPage();
  }

  private loadPage(): void {
    this.api.getOffers(this.nextPage).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: ({ content, page, last }) => {
        const before = this.offers().length;
        // Une offre publiée entre deux pages décale la suite : les doublons sont retirés.
        const known = new Set(this.loaded().map(({ id }) => id));
        this.loaded.update(offers => [...offers, ...content.filter(({ id }) => !known.has(id))]);
        this.nextPage = page + 1;
        this.hasMore.set(!last && content.length > 0);
        // Page sans offre affichable (les miennes, par exemple) : on passe à la suivante.
        if (this.hasMore() && this.offers().length === before) this.loadPage();
        else this.loading.set(false);
      },
      error: error => {
        this.loadError.set(errorMessage(error));
        this.loading.set(false);
      },
    });
  }

  select(offer: SkillOffer | null): void {
    if (this.sending()) return;
    this.sendError.set(null);
    this.selected.set(offer);
  }

  send(): void {
    const offer = this.selected();
    // `sending` change avant l'envoi : un double clic ne peut pas créer deux demandes.
    if (!offer || !this.requestable() || this.sending()) return;
    this.sending.set(true);
    this.sendError.set(null);
    this.api.createExchange(offer).pipe(
      finalize(() => this.sending.set(false)),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe({
      next: exchange => this.created.emit(exchange),
      error: error => {
        const { message, outdated } = requestFailure(error);
        this.sendError.set(message);
        if (outdated) this.outdated.emit();
      },
    });
  }
}
