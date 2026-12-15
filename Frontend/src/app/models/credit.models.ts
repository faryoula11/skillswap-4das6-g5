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
  id: number;
  userId: string;
  balance: number;
  totalEarned: number;
  totalSpent: number;
  status: WalletStatus;
  createdAt: string;
  updatedAt: string;
}

export interface WalletSummaryResponse {
  id: number;
  userId: string;
  availableBalance: number;
  heldBalance: number;
  totalBalance: number;
  totalEarned: number;
  totalSpent: number;
  status: WalletStatus;
  lowBalance: boolean;
  lowBalanceThreshold: number;
  activeHoldsCount: number;
  createdAt: string;
  updatedAt: string;
}

export interface TransactionResponse {
  id: number;
  walletId: number;
  exchangeId: number | null;
  type: TransactionType;
  amount: number;
  balanceAfter: number;
  status: TransactionStatus;
  description: string | null;
  createdAt: string;
}

export interface HoldResponse {
  id: number;
  exchangeId: number;
  learnerUserId: string;
  providerUserId: string;
  amount: number;
  status: HoldStatus;
  createdAt: string;
  resolvedAt: string | null;
}

export interface BalanceCheckResponse {
  userId: string;
  requiredAmount: number;
  availableBalance: number;
  sufficient: boolean;
  walletActive: boolean;
}

export interface CreditStatsResponse {
  totalWallets: number;
  activeWallets: number;
  frozenWallets: number;
  closedWallets: number;
  totalCirculatingBalance: number;
  totalHeldCredits: number;
  activeHoldsCount: number;
  totalTransactionsCount: number;
}

export interface PageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  size: number;
  number: number;
  first: boolean;
  last: boolean;
}

export interface ProblemDetailError {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  errorCode?: string;
  errors?: Record<string, string>;
}
