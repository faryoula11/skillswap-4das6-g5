import { Component, DestroyRef, ElementRef, computed, effect, inject, input, linkedSignal, output, signal, untracked, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { Subscription } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { ExchangeCard } from './exchange-card';
import { ExchangeDetails } from './exchange-details';
import { ExchangeState } from './exchange-state';
import {
  EXCHANGE_STATUS, Exchange, ExchangeStatus, HistoryFilters, HistoryQuery, Loadable, PartnerName, Skill, SpringPage, directionOf, partnerOf, skillLabel,
} from './exchange.models';
import { ExchangeService, errorMessage } from './exchange.service';

const NO_FILTER: HistoryFilters = { status: '', startDate: '', endDate: '' };

/** Historique des échanges, filtré et paginé par le backend. */

@Component({
  selector: 'app-exchange-history',
  imports: [ExchangeCard, ExchangeDetails, ExchangeState, RouterLink],
  templateUrl: './exchange-history.html',
  styleUrl: './exchange-history.scss',
})
export class ExchangeHistory {
  private readonly api = inject(ExchangeService);
  private readonly auth = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);
  private request?: Subscription;
  private shownQuery: HistoryQuery | null = null;
  private focusSummary = false;

  readonly skills = input.required<ReadonlyMap<number, Skill>>();
  readonly partners = input<ReadonlyMap<string, PartnerName>>(new Map());
  /** Change quand les échanges ont été modifiés : la page affichée est relue. */
  readonly version = input(0);
  /** Échanges reçus, dont la page parente doit connaître les compétences. */
  readonly loaded = output<readonly Exchange[]>();
  /** Un échange a changé depuis ses détails. */
  readonly changed = output<void>();

  readonly confirmId = signal<number | null>(null);
  readonly removing = signal(false);
  readonly removalError = signal('');

  remove(id: number): void {
    if (this.removing() || this.confirmId() !== id) return;
    this.removing.set(true);
    this.removalError.set('');
    this.api.removeFromHistory(id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.removing.set(false);
        this.confirmId.set(null);
        this.changed.emit();
      },
      error: error => {
        this.removing.set(false);
        this.removalError.set(errorMessage(error));
      },
    });
  }

  readonly filters = signal(NO_FILTER);
  /** Revient à la première page dès qu'un filtre change. */
  readonly page = linkedSignal({ source: this.filters, computation: () => 0 });
  readonly filtered = computed(() => Object.values(this.filters()).some(Boolean));
  /** Les dates yyyy-MM-dd se comparent comme du texte. */
  readonly invalidPeriod = computed(() => {
    const { startDate, endDate } = this.filters();
    return !!startDate && !!endDate && startDate > endDate;
  });
  private readonly query = computed<HistoryQuery | null>(() =>
    (this.invalidPeriod() ? null : { ...this.filters(), page: this.page() }));

  readonly result = signal<Loadable<SpringPage<Exchange>>>({ state: 'loading' });
  readonly rows = computed(() => {
    const result = this.result();
    const userId = this.auth.user()?.id;
    if (result.state !== 'ready') return [];
    return result.value.content.map(exchange => {
      const direction = directionOf(exchange, userId);
      return { exchange, direction, partner: partnerOf(exchange, direction, this.partners()) };
    });
  });
  readonly openId = signal<number | null>(null);

  readonly statusOptions = Object.entries(EXCHANGE_STATUS).map(([value, { label }]) => ({ value, label }));
  private readonly summary = viewChild<ElementRef<HTMLElement>>('summary');

  constructor() {
    effect(() => {
      const query = this.query();
      this.version();
      untracked(() => this.load(query));
    });
    // Les boutons de pagination disparaissent pendant le chargement : le focus passe au résumé de la nouvelle page.
    effect(() => {
      const summary = this.summary();
      if (!summary || !this.focusSummary) return;
      this.focusSummary = false;
      summary.nativeElement.focus();
    });
  }

  filter(change: Partial<HistoryFilters>): void {
    this.focusSummary = false;
    this.filters.update(filters => ({ ...filters, ...change }));
  }
  filterStatus(event: Event): void {
    this.filter({ status: (event.target as HTMLSelectElement).value as ExchangeStatus | '' });
  }
  filterDate(name: 'startDate' | 'endDate', event: Event): void {
    this.filter({ [name]: (event.target as HTMLInputElement).value });
  }
  goTo(page: number): void {
    this.focusSummary = true;
    this.page.set(page);
  }
  resetFilters(): void {
    this.filter(NO_FILTER);
  }
  retry(): void {
    this.shownQuery = null;
    this.load(this.query());
  }
  toggleDetails(id: number): void {
    this.openId.update(open => (open === id ? null : id));
  }
  skillName(id: number): string {
    return skillLabel(this.skills(), id);
  }

  private load(query: HistoryQuery | null): void {
    this.request?.unsubscribe();
    if (!query) return;
    // Même recherche : simple relecture, l'affichage et les détails ouverts restent en place.
    if (query !== this.shownQuery) {
      this.shownQuery = query;
      this.confirmId.set(null);
      this.openId.set(null);
      this.result.set({ state: 'loading' });
    }
    this.request = this.api.getHistory(query).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: value => {
        // La liste a raccourci depuis l'affichage : retour à la dernière page existante.
        if (!value.content.length && query.page > 0) {
          this.page.set(Math.max(0, Math.min(value.page.totalPages, query.page) - 1));
          return;
        }
        this.result.set({ state: 'ready', value });
        this.loaded.emit(value.content);
      },
      error: error => this.result.set({ state: 'error', message: errorMessage(error) }),
    });
  }
}
