import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { Subscription } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { CreditAdmin } from './credit-admin';
import { CreditHistory } from './credit-history';
import { CreditHolds } from './credit-holds';
import { CreditIcon, CreditIconName } from './credit-icon';
import { CreditState } from './credit-state';
import {
  BalanceCheckResponse, HoldResponse, Loadable, WALLET_STATUS, WalletSummaryResponse, formatCredits,
} from './credit.models';
import { CreditService, creditErrorMessage } from './credit.service';

type CreditTab = 'holds' | 'history' | 'admin';

@Component({
  selector: 'app-credit-page',
  imports: [CreditAdmin, CreditHistory, CreditHolds, CreditIcon, CreditState, RouterLink],
  templateUrl: './credit-page.html',
  styleUrl: './credit-page.scss',
})
export class CreditPage {
  private readonly api = inject(CreditService);
  private readonly auth = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);
  private summaryRequest?: Subscription;
  private holdsRequest?: Subscription;

  readonly summary = signal<Loadable<WalletSummaryResponse>>({ state: 'loading' });
  readonly holds = signal<Loadable<HoldResponse[]>>({ state: 'loading' });
  readonly historyVersion = signal(0);

  readonly view = signal<CreditTab>('holds');
  readonly checkAmount = signal('1');
  readonly checking = signal(false);
  readonly checkResult = signal<Loadable<BalanceCheckResponse> | null>(null);

  readonly isAdmin = computed(() => this.auth.hasRole('ADMIN') || this.auth.hasRole('credit_admin'));
  readonly tabs = computed<{ value: CreditTab; label: string }[]>(() => {
    const base: { value: CreditTab; label: string }[] = [
      { value: 'holds', label: 'Réservations (Escrow)' },
      { value: 'history', label: 'Historique des transactions' },
    ];
    if (this.isAdmin()) base.push({ value: 'admin', label: 'Administration' });
    return base;
  });

  readonly walletStatuses = WALLET_STATUS;
  readonly formatCredits = formatCredits;

  readonly statisticCards = computed<{
    label: string;
    icon: CreditIconName;
    tone: string;
    value: string;
    hint?: string;
    unknown?: boolean;
  }[]>(() => {
    const current = this.summary();
    const s = current.state === 'ready' ? current.value : null;
    return [
      {
        label: 'Solde disponible',
        icon: 'wallet',
        tone: 'card-lime',
        value: s ? `${formatCredits(s.availableBalance)} cr` : '—',
        hint: s ? WALLET_STATUS[s.status].label : undefined,
        unknown: !s,
      },
      {
        label: 'Bloqués en escrow',
        icon: 'lock',
        tone: 'peach',
        value: s ? `${formatCredits(s.heldBalance)} cr` : '—',
        hint: s ? `${s.activeHoldsCount} échange(s) en cours` : undefined,
        unknown: !s,
      },
      {
        label: 'Total gagné',
        icon: 'arrowUp',
        tone: 'card-lavender',
        value: s ? `+${formatCredits(s.totalEarned)} cr` : '—',
        hint: 'Bonus & cours enseignés',
        unknown: !s,
      },
      {
        label: 'Total dépensé',
        icon: 'arrowDown',
        tone: '',
        value: s ? `${formatCredits(s.totalSpent)} cr` : '—',
        hint: s ? `Total global : ${formatCredits(s.totalBalance)} cr` : undefined,
        unknown: !s,
      },
    ];
  });

  constructor() {
    this.refreshAll();
  }

  refreshAll(quiet = false): void {
    this.loadSummary(quiet);
    this.loadHolds(quiet);
    if (quiet) this.historyVersion.update(v => v + 1);
  }

  loadSummary(quiet = false): void {
    this.summaryRequest?.unsubscribe();
    if (!quiet) this.summary.set({ state: 'loading' });
    this.summaryRequest = this.api.getMySummary().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: value => this.summary.set({ state: 'ready', value }),
      error: error => this.summary.set({ state: 'error', message: creditErrorMessage(error) }),
    });
  }

  loadHolds(quiet = false): void {
    this.holdsRequest?.unsubscribe();
    if (!quiet) this.holds.set({ state: 'loading' });
    this.holdsRequest = this.api.getMyHolds().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: value => this.holds.set({ state: 'ready', value }),
      error: error => this.holds.set({ state: 'error', message: creditErrorMessage(error) }),
    });
  }

  showView(tab: CreditTab): void {
    this.view.set(tab);
  }

  switchTab(event: Event, delta: number): void {
    event.preventDefault();
    const list = this.tabs();
    const index = list.findIndex(t => t.value === this.view());
    const next = list[(index + delta + list.length) % list.length];
    this.showView(next.value);
    document.getElementById(`credit-tab-${next.value}`)?.focus();
  }

  runCheck(): void {
    const amount = Number(this.checkAmount().trim());
    if (!Number.isFinite(amount) || amount <= 0) {
      this.checkResult.set({ state: 'error', message: 'Saisis un nombre de crédits strictement positif.' });
      return;
    }
    this.checking.set(true);
    this.checkResult.set({ state: 'loading' });
    this.api.checkMyBalance(amount).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: value => {
        this.checking.set(false);
        this.checkResult.set({ state: 'ready', value });
      },
      error: error => {
        this.checking.set(false);
        this.checkResult.set({ state: 'error', message: creditErrorMessage(error) });
      },
    });
  }
}
