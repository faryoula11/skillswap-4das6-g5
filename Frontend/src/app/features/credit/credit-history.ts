import { Component, DestroyRef, ElementRef, computed, effect, inject, input, linkedSignal, signal, untracked, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subscription } from 'rxjs';
import { CreditIcon } from './credit-icon';
import { CreditState } from './credit-state';
import {
  CreditPage, Loadable, TRANSACTION_TYPE, TransactionFilters, TransactionQuery, TransactionResponse,
  TransactionType, formatCredits, formatDateTime,
} from './credit.models';
import { CreditService, creditErrorMessage } from './credit.service';

const NO_FILTER: TransactionFilters = { type: '', exchangeId: '', startDate: '', endDate: '' };

@Component({
  selector: 'app-credit-history',
  imports: [CreditIcon, CreditState],
  templateUrl: './credit-history.html',
  styleUrl: './credit-history.scss',
})
export class CreditHistory {
  private readonly api = inject(CreditService);
  private readonly destroyRef = inject(DestroyRef);
  private request?: Subscription;
  private shownQuery: TransactionQuery | null = null;
  private focusSummary = false;

  readonly version = input(0);

  readonly filters = signal<TransactionFilters>(NO_FILTER);
  readonly page = linkedSignal({ source: this.filters, computation: () => 0 });
  readonly filtered = computed(() => Object.values(this.filters()).some(Boolean));
  readonly invalidPeriod = computed(() => {
    const { startDate, endDate } = this.filters();
    return !!startDate && !!endDate && startDate > endDate;
  });

  private readonly query = computed<TransactionQuery | null>(() =>
    this.invalidPeriod() ? null : { ...this.filters(), page: this.page() },
  );

  readonly result = signal<Loadable<CreditPage<TransactionResponse>>>({ state: 'loading' });
  readonly typeOptions = Object.entries(TRANSACTION_TYPE).map(([value, { label }]) => ({
    value: value as TransactionType,
    label,
  }));
  readonly types = TRANSACTION_TYPE;
  readonly formatCredits = formatCredits;
  readonly formatDateTime = formatDateTime;

  private readonly summary = viewChild<ElementRef<HTMLElement>>('summary');

  constructor() {
    effect(() => {
      const query = this.query();
      this.version();
      untracked(() => this.load(query));
    });
    effect(() => {
      const summary = this.summary();
      if (!summary || !this.focusSummary) return;
      this.focusSummary = false;
      summary.nativeElement.focus();
    });
  }

  filter(change: Partial<TransactionFilters>): void {
    this.focusSummary = false;
    this.filters.update(f => ({ ...f, ...change }));
  }

  filterType(event: Event): void {
    this.filter({ type: (event.target as HTMLSelectElement).value as TransactionType | '' });
  }

  filterExchange(event: Event): void {
    this.filter({ exchangeId: (event.target as HTMLInputElement).value });
  }

  filterDate(field: 'startDate' | 'endDate', event: Event): void {
    this.filter({ [field]: (event.target as HTMLInputElement).value });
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

  private load(query: TransactionQuery | null): void {
    this.request?.unsubscribe();
    if (!query) return;
    if (query !== this.shownQuery) {
      this.shownQuery = query;
      this.result.set({ state: 'loading' });
    }
    this.request = this.api.getMyTransactions(query).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: value => {
        if (!value.content.length && query.page > 0) {
          this.page.set(Math.max(0, Math.min(value.totalPages, query.page) - 1));
          return;
        }
        this.result.set({ state: 'ready', value });
      },
      error: error => this.result.set({ state: 'error', message: creditErrorMessage(error) }),
    });
  }
}
