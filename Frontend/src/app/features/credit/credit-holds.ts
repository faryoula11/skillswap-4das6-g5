import { Component, DestroyRef, computed, inject, input, output, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { CreditIcon } from './credit-icon';
import { CreditState } from './credit-state';
import {
  HOLD_STATUS, HoldResponse, HoldStatus, Loadable, formatCredits, formatDateTime,
} from './credit.models';
import { CreditService, creditErrorMessage } from './credit.service';

type HoldAction = 'release' | 'refund';

@Component({
  selector: 'app-credit-holds',
  imports: [CreditIcon, CreditState, RouterLink],
  templateUrl: './credit-holds.html',
  styleUrl: './credit-holds.scss',
})
export class CreditHolds {
  private readonly api = inject(CreditService);
  private readonly auth = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);

  readonly holds = input.required<Loadable<HoldResponse[]>>();
  readonly changed = output<void>();

  readonly statusFilter = signal<HoldStatus | 'all'>('all');
  readonly lookupId = signal('');
  readonly lookupResult = signal<Loadable<HoldResponse> | null>(null);

  readonly choice = signal<{ readonly exchangeId: number; readonly action: HoldAction } | null>(null);
  readonly running = signal(false);
  readonly notice = signal<{ readonly success: boolean; readonly message: string } | null>(null);

  // Réservation directe (Admin ou test d'escrow)
  readonly showReserveForm = signal(false);
  readonly reserveExchangeId = signal('');
  readonly reserveLearnerId = signal('');
  readonly reserveProviderId = signal('');
  readonly reserveAmount = signal('1.00');
  readonly reserving = signal(false);
  readonly reserveError = signal<string | null>(null);

  readonly isAdmin = computed(() => this.auth.hasRole('ADMIN') || this.auth.hasRole('credit_admin'));
  readonly statuses = HOLD_STATUS;
  readonly formatCredits = formatCredits;
  readonly formatDateTime = formatDateTime;

  readonly filterOptions: readonly { value: HoldStatus | 'all'; label: string }[] = [
    { value: 'all', label: 'Toutes' },
    { value: 'HELD', label: 'En réserve' },
    { value: 'RELEASED', label: 'Transférées' },
    { value: 'REFUNDED', label: 'Remboursées' },
  ];

  readonly visibleHolds = computed(() => {
    const current = this.holds();
    if (current.state !== 'ready') return [];
    const filter = this.statusFilter();
    return filter === 'all' ? current.value : current.value.filter(h => h.status === filter);
  });

  roleLabel(hold: HoldResponse): string {
    const me = this.auth.user()?.id;
    if (!me) return 'Participant';
    if (hold.learnerUserId === me) return 'Tu apprends (débité)';
    if (hold.providerUserId === me) return 'Tu enseignes (bénéficiaire)';
    return 'Supervision';
  }

  choose(exchangeId: number, action: HoldAction | null): void {
    if (!this.running()) this.choice.set(action ? { exchangeId, action } : null);
  }

  confirmAction(): void {
    const current = this.choice();
    if (!current || this.running()) return;
    this.running.set(true);
    this.notice.set(null);

    const eventId = `ui-${current.action}-${current.exchangeId}-${crypto.randomUUID().slice(0, 8)}`;
    const call = current.action === 'release'
      ? this.api.releaseHold(current.exchangeId, eventId)
      : this.api.refundHold(current.exchangeId, eventId);

    call.pipe(
      finalize(() => {
        this.running.set(false);
        this.choice.set(null);
      }),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe({
      next: () => {
        this.notice.set({
          success: true,
          message: current.action === 'release'
            ? `Échange n° ${current.exchangeId} : les crédits ont été transférés à l'enseignant.`
            : `Échange n° ${current.exchangeId} : les crédits ont été remboursés à l'apprenant.`,
        });
        this.changed.emit();
      },
      error: error => this.notice.set({ success: false, message: creditErrorMessage(error) }),
    });
  }

  findByExchange(): void {
    const raw = this.lookupId().trim();
    const id = Number(raw);
    if (!raw || !Number.isInteger(id) || id <= 0) {
      this.lookupResult.set({ state: 'error', message: "Saisis un numéro d'échange valide." });
      return;
    }
    this.lookupResult.set({ state: 'loading' });
    this.api.getHoldByExchangeId(id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: value => this.lookupResult.set({ state: 'ready', value }),
      error: error => this.lookupResult.set({ state: 'error', message: creditErrorMessage(error) }),
    });
  }

  clearLookup(): void {
    this.lookupId.set('');
    this.lookupResult.set(null);
  }

  submitManualHold(): void {
    if (this.reserving()) return;
    const exchangeId = Number(this.reserveExchangeId().trim());
    const amount = Number(this.reserveAmount().trim());
    const learnerUserId = this.reserveLearnerId().trim();
    const providerUserId = this.reserveProviderId().trim();

    if (!Number.isInteger(exchangeId) || exchangeId <= 0 || !learnerUserId || !providerUserId || !Number.isFinite(amount) || amount <= 0) {
      this.reserveError.set('Renseigne un échange positif, deux identifiants Keycloak et un montant strictement positif.');
      return;
    }

    this.reserving.set(true);
    this.reserveError.set(null);
    this.api.reserveHold({
      exchangeId,
      learnerUserId,
      providerUserId,
      amount,
      eventId: `ui-hold-${exchangeId}-${crypto.randomUUID().slice(0, 8)}`,
    }).pipe(
      finalize(() => this.reserving.set(false)),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe({
      next: () => {
        this.showReserveForm.set(false);
        this.reserveExchangeId.set('');
        this.reserveLearnerId.set('');
        this.reserveProviderId.set('');
        this.notice.set({ success: true, message: `Réservation créée pour l'échange n° ${exchangeId}.` });
        this.changed.emit();
      },
      error: error => this.reserveError.set(creditErrorMessage(error)),
    });
  }
}
