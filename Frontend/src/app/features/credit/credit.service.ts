import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Observable, tap } from 'rxjs';
import {
  BalanceCheckResponse,
  CreditPage,
  CreditStatsResponse,
  HoldRequest,
  HoldResponse,
  HoldStatus,
  ProblemDetailError,
  TransactionQuery,
  TransactionResponse,
  WalletResponse,
  WalletStatus,
  WalletSummaryResponse,
} from './credit.models';

const TRANSACTIONS_PAGE_SIZE = 10;
const WALLETS_PAGE_SIZE = 10;

/** Appels du microservice credit-service via l'API Gateway (/api/credits/**). */
@Injectable({ providedIn: 'root' })
export class CreditService {
  // Optionnel pour ne pas casser les tests unitaires du shell qui n'injectent pas HttpClient.
  private readonly http = inject(HttpClient, { optional: true });

  /** Dernier résumé connu pour synchroniser la navbar, l'accueil et la page Portefeuille. */
  readonly summary = signal<WalletSummaryResponse | null>(null);

  getMyWallet(): Observable<WalletResponse> {
    return this.requireHttp().get<WalletResponse>('/api/credits/me');
  }

  getMySummary(): Observable<WalletSummaryResponse> {
    return this.requireHttp()
      .get<WalletSummaryResponse>('/api/credits/me/summary')
      .pipe(tap(summary => this.summary.set(summary)));
  }

  clearSummary(): void {
    this.summary.set(null);
  }

  checkMyBalance(amount: number): Observable<BalanceCheckResponse> {
    const params = new HttpParams().set('amount', amount.toFixed(2));
    return this.requireHttp().get<BalanceCheckResponse>('/api/credits/me/check', { params });
  }

  getMyTransactions({ page, type, exchangeId, startDate, endDate }: TransactionQuery): Observable<CreditPage<TransactionResponse>> {
    let params = new HttpParams().set('page', String(page)).set('size', String(TRANSACTIONS_PAGE_SIZE));
    if (type) params = params.set('type', type);
    const parsedExchange = exchangeId.trim() ? Number(exchangeId.trim()) : null;
    if (parsedExchange && Number.isFinite(parsedExchange) && parsedExchange > 0) {
      params = params.set('exchangeId', String(parsedExchange));
    }
    if (startDate) params = params.set('startDate', startDate);
    if (endDate) params = params.set('endDate', endDate);
    return this.requireHttp().get<CreditPage<TransactionResponse>>('/api/credits/me/transactions', { params });
  }

  getMyHolds(status?: HoldStatus | ''): Observable<HoldResponse[]> {
    let params = new HttpParams();
    if (status) params = params.set('status', status);
    return this.requireHttp().get<HoldResponse[]>('/api/credits/me/holds', { params });
  }

  getHoldByExchangeId(exchangeId: number): Observable<HoldResponse> {
    return this.requireHttp().get<HoldResponse>(`/api/credits/holds/${exchangeId}`);
  }

  reserveHold(request: HoldRequest): Observable<HoldResponse> {
    return this.requireHttp().post<HoldResponse>('/api/credits/holds', request);
  }

  releaseHold(exchangeId: number, eventId: string): Observable<HoldResponse> {
    return this.requireHttp().post<HoldResponse>(`/api/credits/holds/${exchangeId}/release`, { eventId });
  }

  refundHold(exchangeId: number, eventId: string): Observable<HoldResponse> {
    return this.requireHttp().post<HoldResponse>(`/api/credits/holds/${exchangeId}/refund`, { eventId });
  }

  // ---- Administration (rôles ADMIN ou credit_admin) ----

  getAdminStats(): Observable<CreditStatsResponse> {
    return this.requireHttp().get<CreditStatsResponse>('/api/credits/admin/stats');
  }

  listWallets(filters: {
    status?: WalletStatus | '';
    search?: string;
    page?: number;
    size?: number;
  }): Observable<CreditPage<WalletResponse>> {
    let params = new HttpParams()
      .set('page', String(filters.page ?? 0))
      .set('size', String(filters.size ?? WALLETS_PAGE_SIZE));
    if (filters.status) params = params.set('status', filters.status);
    if (filters.search?.trim()) params = params.set('search', filters.search.trim());
    return this.requireHttp().get<CreditPage<WalletResponse>>('/api/credits/admin/wallets', { params });
  }

  createWallet(userId: string, initialCredits?: number | null): Observable<WalletResponse> {
    return this.requireHttp().post<WalletResponse>('/api/credits/admin/wallets', {
      userId: userId.trim(),
      initialCredits: initialCredits ?? null,
    });
  }

  getWalletByUserId(userId: string): Observable<WalletResponse> {
    return this.requireHttp().get<WalletResponse>(`/api/credits/admin/wallets/${encodeURIComponent(userId)}`);
  }

  getWalletTransactions(userId: string, page = 0, size = 10): Observable<CreditPage<TransactionResponse>> {
    const params = new HttpParams().set('page', String(page)).set('size', String(size));
    return this.requireHttp().get<CreditPage<TransactionResponse>>(
      `/api/credits/admin/wallets/${encodeURIComponent(userId)}/transactions`,
      { params },
    );
  }

  updateWalletStatus(userId: string, status: WalletStatus, reason?: string): Observable<WalletResponse> {
    return this.requireHttp().patch<WalletResponse>(`/api/credits/admin/wallets/${encodeURIComponent(userId)}/status`, {
      status,
      reason: reason?.trim() || null,
    });
  }

  closeWallet(userId: string): Observable<void> {
    return this.requireHttp().delete<void>(`/api/credits/admin/wallets/${encodeURIComponent(userId)}`);
  }

  topupWallet(userId: string, amount: number, description?: string): Observable<WalletResponse> {
    return this.requireHttp().post<WalletResponse>(`/api/credits/admin/wallets/${encodeURIComponent(userId)}/topup`, {
      amount,
      eventId: `ui-topup-${crypto.randomUUID()}`,
      description: description?.trim() || 'Ajustement administrateur (+)',
    });
  }

  deductWallet(userId: string, amount: number, description?: string): Observable<WalletResponse> {
    return this.requireHttp().post<WalletResponse>(`/api/credits/admin/wallets/${encodeURIComponent(userId)}/deduct`, {
      amount,
      eventId: `ui-deduct-${crypto.randomUUID()}`,
      description: description?.trim() || 'Ajustement administrateur (-)',
    });
  }

  private requireHttp(): HttpClient {
    if (!this.http) throw new Error('HttpClient indisponible');
    return this.http;
  }
}

export function creditErrorMessage(error: unknown): string {
  if (!(error instanceof HttpErrorResponse)) {
    return 'Le service de crédits est indisponible pour le moment. Réessaie dans un instant.';
  }
  if (error.status === 0) {
    return 'La passerelle API ou credit-service ne répond pas pour le moment.';
  }
  if (error.status === 401) {
    return 'Ta session a expiré. Reconnecte-toi pour continuer.';
  }
  const problem = error.error as ProblemDetailError | null;
  if (problem && typeof problem === 'object') {
    const fieldErrors = problem.errors
      ? Object.entries(problem.errors)
          .map(([field, msg]) => `${field} : ${msg}`)
          .join(' · ')
      : '';
    const detail = [problem.detail, fieldErrors].filter(Boolean).join(' — ');
    if (detail) return detail;
    if (problem.title) return problem.title;
  }
  switch (error.status) {
    case 402:
      return "Solde insuffisant pour effectuer cette réservation de crédits.";
    case 403:
      return "Tu n'as pas les droits nécessaires pour cette action.";
    case 404:
      return 'Ressource introuvable dans credit-service.';
    case 409:
      return 'Opération impossible : conflit avec l’état actuel du portefeuille ou de la réservation.';
    default:
      return 'Le service de crédits est indisponible pour le moment. Réessaie dans un instant.';
  }
}
