import { Component, DestroyRef, OnInit, inject, output, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Observable, finalize } from 'rxjs';
import { CreditIcon } from './credit-icon';
import { CreditState } from './credit-state';
import {
  CreditPage, CreditStatsResponse, Loadable, TRANSACTION_TYPE, TransactionResponse, WALLET_STATUS,
  WalletResponse, WalletStatus, formatCredits, formatDateTime,
} from './credit.models';
import { CreditService, creditErrorMessage } from './credit.service';

@Component({
  selector: 'app-credit-admin',
  imports: [CreditIcon, CreditState],
  templateUrl: './credit-admin.html',
  styleUrl: './credit-admin.scss',
})
export class CreditAdmin implements OnInit {
  private readonly api = inject(CreditService);
  private readonly destroyRef = inject(DestroyRef);

  readonly changed = output<void>();

  readonly stats = signal<Loadable<CreditStatsResponse>>({ state: 'loading' });
  readonly wallets = signal<Loadable<CreditPage<WalletResponse>>>({ state: 'loading' });

  readonly search = signal('');
  readonly statusFilter = signal<WalletStatus | ''>('');
  readonly page = signal(0);

  readonly newUserId = signal('');
  readonly newInitial = signal('');
  readonly creating = signal(false);

  readonly adjustTarget = signal<string | null>(null);
  readonly adjustAmount = signal('1.00');
  readonly adjustReason = signal('');
  readonly busy = signal(false);

  readonly inspectedUserId = signal<string | null>(null);
  readonly inspectedTxs = signal<Loadable<CreditPage<TransactionResponse>> | null>(null);

  readonly notice = signal<{ readonly success: boolean; readonly message: string } | null>(null);

  readonly walletStatuses = WALLET_STATUS;
  readonly txTypes = TRANSACTION_TYPE;
  readonly formatCredits = formatCredits;
  readonly formatDateTime = formatDateTime;

  ngOnInit(): void {
    this.refreshAll();
  }

  refreshAll(): void {
    this.loadStats();
    this.loadWallets(this.page());
  }

  loadStats(): void {
    this.stats.set({ state: 'loading' });
    this.api.getAdminStats().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: value => this.stats.set({ state: 'ready', value }),
      error: error => this.stats.set({ state: 'error', message: creditErrorMessage(error) }),
    });
  }

  loadWallets(page = 0): void {
    this.page.set(page);
    this.wallets.set({ state: 'loading' });
    this.api.listWallets({
      status: this.statusFilter(),
      search: this.search(),
      page,
      size: 10,
    }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: value => this.wallets.set({ state: 'ready', value }),
      error: error => this.wallets.set({ state: 'error', message: creditErrorMessage(error) }),
    });
  }

  createWallet(): void {
    if (this.creating()) return;
    const userId = this.newUserId().trim();
    if (!userId) {
      this.notice.set({ success: false, message: "Saisis l'identifiant utilisateur (sub Keycloak)." });
      return;
    }
    const rawInitial = this.newInitial().trim();
    const initialCredits = rawInitial ? Number(rawInitial) : null;
    if (initialCredits !== null && (!Number.isFinite(initialCredits) || initialCredits < 0)) {
      this.notice.set({ success: false, message: 'Le solde initial doit être positif ou nul.' });
      return;
    }

    this.creating.set(true);
    this.notice.set(null);
    this.api.createWallet(userId, initialCredits).pipe(
      finalize(() => this.creating.set(false)),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe({
      next: wallet => {
        this.newUserId.set('');
        this.newInitial.set('');
        this.notice.set({ success: true, message: `Portefeuille créé pour ${wallet.userId} (${formatCredits(wallet.balance)} cr).` });
        this.refreshAll();
        this.changed.emit();
      },
      error: error => this.notice.set({ success: false, message: creditErrorMessage(error) }),
    });
  }

  openAdjust(userId: string): void {
    this.adjustTarget.set(this.adjustTarget() === userId ? null : userId);
    this.adjustAmount.set('1.00');
    this.adjustReason.set('');
  }

  applyAdjustment(kind: 'topup' | 'deduct'): void {
    const userId = this.adjustTarget();
    const amount = Number(this.adjustAmount().trim());
    if (!userId || this.busy() || !Number.isFinite(amount) || amount <= 0) {
      this.notice.set({ success: false, message: 'Saisis un montant strictement positif.' });
      return;
    }
    this.busy.set(true);
    this.notice.set(null);
    const call = kind === 'topup'
      ? this.api.topupWallet(userId, amount, this.adjustReason())
      : this.api.deductWallet(userId, amount, this.adjustReason());

    call.pipe(
      finalize(() => this.busy.set(false)),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe({
      next: updated => {
        this.notice.set({
          success: true,
          message: `${kind === 'topup' ? '+' : '-'}${formatCredits(amount)} cr appliqué à ${updated.userId} · Nouveau solde : ${formatCredits(updated.balance)} cr.`,
        });
        this.adjustTarget.set(null);
        this.refreshAll();
        this.changed.emit();
      },
      error: error => this.notice.set({ success: false, message: creditErrorMessage(error) }),
    });
  }

  setStatus(userId: string, status: WalletStatus): void {
    if (this.busy()) return;
    this.busy.set(true);
    this.notice.set(null);
    const call: Observable<unknown> = status === 'CLOSED'
      ? this.api.closeWallet(userId)
      : this.api.updateWalletStatus(userId, status);

    call.pipe(
      finalize(() => this.busy.set(false)),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe({
      next: () => {
        this.notice.set({ success: true, message: `Portefeuille ${userId} mis à jour : ${WALLET_STATUS[status].label}.` });
        this.refreshAll();
        this.changed.emit();
      },
      error: (error: unknown) => this.notice.set({ success: false, message: creditErrorMessage(error) }),
    });
  }

  inspectTransactions(userId: string, page = 0): void {
    this.inspectedUserId.set(userId);
    this.inspectedTxs.set({ state: 'loading' });
    this.api.getWalletTransactions(userId, page, 8).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: value => this.inspectedTxs.set({ state: 'ready', value }),
      error: error => this.inspectedTxs.set({ state: 'error', message: creditErrorMessage(error) }),
    });
  }
}
