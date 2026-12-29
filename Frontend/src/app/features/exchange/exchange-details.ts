import { Component, DestroyRef, effect, inject, input, output, signal, untracked } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Observable, Subscription, finalize, forkJoin, fromEvent, interval, merge } from 'rxjs';
import { ExchangePartner } from './exchange-partner';
import { ExchangeSessions } from './exchange-sessions';
import { ExchangeState } from './exchange-state';
import { EXCHANGE_STATUS, Exchange, Loadable, Partner, Skill, TrainingSession, formatDate } from './exchange.models';
import { ExchangeService, errorMessage } from './exchange.service';

/** Intervalle de relecture, pour voir les actions de l'autre participant. */
export const POLLING_INTERVAL = 15_000;

interface Details {
  readonly exchange: Exchange;
  readonly sessions: TrainingSession[];
}

/** Détails d'un échange, chargés à l'ouverture puis à chaque changement de `version`. */
@Component({
  selector: 'app-exchange-details',
  imports: [ExchangePartner, ExchangeSessions, ExchangeState],
  template: `
    @let current = details();
    @switch (current.state) {
      @case ('loading') { <app-exchange-state kind="loading" heading="Chargement des détails…" [rows]="1" /> }
      @case ('error') {
        <app-exchange-state kind="error" heading="Les détails n'ont pas pu être chargés" [message]="current.message" [inline]="true">
          <button class="button button-secondary" type="button" (click)="load()">Réessayer</button>
        </app-exchange-state>
      }
      @case ('ready') {
        <dl>
          <div><dt>{{ partner().role }}</dt><dd><app-exchange-partner [partner]="partner()" fallback="Nom indisponible" /></dd></div>
          <div><dt>Statut</dt><dd>{{ statuses[current.value.exchange.status].label }}</dd></div>
          @if (skill()?.categoryName; as category) { <div><dt>Catégorie</dt><dd>{{ category }}</dd></div> }
          @if (current.value.exchange.createdAt; as date) { <div><dt>Demande créée le</dt><dd>{{ formatDate(date) }}</dd></div> }
          @if (current.value.exchange.completedAt; as date) { <div><dt>Terminé le</dt><dd>{{ formatDate(date) }}</dd></div> }
        </dl>
        @if (skill()?.description; as description) { <p>{{ description }}</p> }
        <app-exchange-sessions [exchange]="current.value.exchange" [sessions]="current.value.sessions"
          [refreshing]="refreshing()" (saved)="applySession($event)" (outdated)="changed.emit()" />
        <p class="reference">Échange n° {{ current.value.exchange.id }}</p>
      }
    }
  `,
  styles: `
    :host { display: grid; justify-items: start; gap: var(--space-4); padding-top: var(--space-4); border-top: 1px solid var(--color-border); }
    p, dl, dd { margin: 0; line-height: 1.5; overflow-wrap: anywhere; }
    dl { display: flex; flex-wrap: wrap; gap: var(--space-3) var(--space-6); }
    dt, .reference { color: var(--color-muted); font-size: .88rem; }
    .reference { justify-self: end; font-size: .8rem; }
    dd { font-weight: 650; }
  `,
})
export class ExchangeDetails {
  private readonly api = inject(ExchangeService);
  private readonly destroyRef = inject(DestroyRef);
  private request?: Subscription;

  readonly exchangeId = input.required<number>();
  readonly partner = input.required<Partner>();
  readonly skill = input<Skill>();
  readonly version = input(0);
  /** L'échange ou sa séance a changé : la page doit s'actualiser. */
  readonly changed = output<void>();
  readonly details = signal<Loadable<Details>>({ state: 'loading' });

  readonly refreshing = signal(false);

  readonly statuses = EXCHANGE_STATUS;
  readonly formatDate = formatDate;

  constructor() {
    effect(() => {
      this.version();
      untracked(() => this.load());
    });
    merge(interval(POLLING_INTERVAL), fromEvent(document, 'visibilitychange'))
      .pipe(takeUntilDestroyed())
      .subscribe(() => this.poll());
  }

  /** Affiche tout de suite la séance renvoyée par le backend, pour ne pas reproposer l'ancienne action. */
  applySession(saved: TrainingSession): void {
    // Une relecture partie avant l'action rapporterait l'ancien état.
    this.request?.unsubscribe();
    this.details.update(current => current.state !== 'ready' ? current : {
      state: 'ready',
      value: { ...current.value, sessions: [...current.value.sessions.filter(session => session.id !== saved.id), saved] },
    });
    this.changed.emit();
  }

  load(): void {
    this.request?.unsubscribe();
    if (this.details().state === 'error') this.details.set({ state: 'loading' });
    this.refreshing.set(true);
    this.request = this.read().pipe(finalize(() => this.refreshing.set(false))).subscribe({
      next: value => this.details.set({ state: 'ready', value }),
      error: error => this.details.set({ state: 'error', message: errorMessage(error) }),
    });
  }

  /** Relecture discrète : un échec garde l'affichage, un changement actualise aussi la page. */
  private poll(): void {
    const current = this.details();
    if (document.visibilityState !== 'visible' || current.state !== 'ready' || this.request?.closed === false) return;
    if (!['PENDING', 'ACCEPTED'].includes(current.value.exchange.status)) return;
    this.request = this.read().subscribe({
      next: value => {
        if (JSON.stringify(value) === JSON.stringify(current.value)) return;
        this.details.set({ state: 'ready', value });
        this.changed.emit();
      },
      error: () => undefined,
    });
  }

  private read(): Observable<Details> {
    return forkJoin({
      exchange: this.api.getById(this.exchangeId()),
      sessions: this.api.getSessions(this.exchangeId()),
    }).pipe(takeUntilDestroyed(this.destroyRef));
  }
}
