// Contrats de credit-service (dates : LocalDateTime Java, sans fuseau).

export type WalletStatus = 'ACTIVE' | 'FROZEN' | 'CLOSED';
export type HoldStatus = 'HELD' | 'RELEASED' | 'REFUNDED';
export type TransactionStatus = 'PENDING' | 'COMPLETED' | 'CANCELLED';
export type TransactionType =
  | 'WELCOME_BONUS'
  | 'HOLD'
  | 'TRANSFER_IN'
  | 'TRANSFER_OUT'
  | 'REFUND'
  | 'ADMIN_ADJUSTMENT';

export interface WalletResponse {
  readonly id: number;
  readonly userId: string;
  readonly balance: number;
  readonly totalEarned: number;
  readonly totalSpent: number;
  readonly status: WalletStatus;
  readonly createdAt: string;
  readonly updatedAt: string;
}

export interface WalletSummaryResponse {
  readonly id: number;
  readonly userId: string;
  readonly availableBalance: number;
  readonly heldBalance: number;
  readonly totalBalance: number;
  readonly totalEarned: number;
  readonly totalSpent: number;
  readonly status: WalletStatus;
  readonly lowBalance: boolean;
  readonly lowBalanceThreshold: number;
  readonly activeHoldsCount: number;
  readonly createdAt: string;
  readonly updatedAt: string;
}

export interface TransactionResponse {
  readonly id: number;
  readonly walletId: number;
  readonly exchangeId: number | null;
  readonly type: TransactionType;
  readonly amount: number;
  readonly balanceAfter: number;
  readonly status: TransactionStatus;
  readonly description: string | null;
  readonly createdAt: string;
}

export interface HoldResponse {
  readonly id: number;
  readonly exchangeId: number;
  readonly learnerUserId: string;
  readonly providerUserId: string;
  readonly amount: number;
  readonly status: HoldStatus;
  readonly createdAt: string;
  readonly resolvedAt: string | null;
}

export interface HoldRequest {
  readonly exchangeId: number;
  readonly learnerUserId: string;
  readonly providerUserId: string;
  readonly amount: number;
  readonly eventId: string;
}

export interface BalanceCheckResponse {
  readonly userId: string;
  readonly requiredAmount: number;
  readonly availableBalance: number;
  readonly sufficient: boolean;
  readonly walletActive: boolean;
}

export interface CreditStatsResponse {
  readonly totalWallets: number;
  readonly activeWallets: number;
  readonly frozenWallets: number;
  readonly closedWallets: number;
  readonly totalCirculatingBalance: number;
  readonly totalHeldCredits: number;
  readonly activeHoldsCount: number;
  readonly totalTransactionsCount: number;
}

/** Format Spring Page<T> standard renvoyé par credit-service. */
export interface CreditPage<T> {
  readonly content: readonly T[];
  readonly totalElements: number;
  readonly totalPages: number;
  readonly size: number;
  readonly number: number;
  readonly first: boolean;
  readonly last: boolean;
}

export interface TransactionFilters {
  readonly type: TransactionType | '';
  readonly exchangeId: string;
  readonly startDate: string;
  readonly endDate: string;
}

export interface TransactionQuery extends TransactionFilters {
  readonly page: number;
}

export interface ProblemDetailError {
  readonly type?: string;
  readonly title?: string;
  readonly status?: number;
  readonly detail?: string;
  readonly errorCode?: string;
  readonly errors?: Record<string, string>;
}

export type Loadable<T> =
  | { readonly state: 'loading' }
  | { readonly state: 'error'; readonly message: string }
  | { readonly state: 'ready'; readonly value: T };

export const WALLET_STATUS: Record<WalletStatus, { readonly label: string; readonly badge: string }> = {
  ACTIVE: { label: 'Actif', badge: 'badge-success' },
  FROZEN: { label: 'Gelé', badge: 'badge-warning' },
  CLOSED: { label: 'Clôturé', badge: 'badge-danger' },
};

export const HOLD_STATUS: Record<HoldStatus, { readonly label: string; readonly badge: string }> = {
  HELD: { label: 'En réserve', badge: 'badge-warning' },
  RELEASED: { label: 'Transféré', badge: 'badge-success' },
  REFUNDED: { label: 'Remboursé', badge: 'badge-info' },
};

export const TRANSACTION_TYPE: Record<
  TransactionType,
  { readonly label: string; readonly badge: string; readonly sign: '+' | '-' | '' }
> = {
  WELCOME_BONUS: { label: 'Bonus de bienvenue', badge: 'badge-success', sign: '+' },
  HOLD: { label: 'Réservation (escrow)', badge: 'badge-warning', sign: '-' },
  TRANSFER_IN: { label: 'Crédits reçus', badge: 'badge-success', sign: '+' },
  TRANSFER_OUT: { label: 'Transfert confirmé', badge: 'badge-info', sign: '' },
  REFUND: { label: 'Remboursement', badge: 'badge-info', sign: '+' },
  ADMIN_ADJUSTMENT: { label: 'Ajustement admin', badge: '', sign: '' },
};

const DATE = new Intl.DateTimeFormat('fr-FR', { dateStyle: 'long' });
const DATE_TIME = new Intl.DateTimeFormat('fr-FR', { dateStyle: 'medium', timeStyle: 'short' });
const NUMBER = new Intl.NumberFormat('fr-FR', { minimumFractionDigits: 0, maximumFractionDigits: 2 });

export function formatCredits(value: number | null | undefined): string {
  if (value === null || value === undefined || Number.isNaN(value)) return '—';
  return NUMBER.format(value);
}

export const formatDate = (value: string) => DATE.format(new Date(value));
export const formatDateTime = (value: string) => DATE_TIME.format(new Date(value));
