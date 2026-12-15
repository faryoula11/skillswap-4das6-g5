import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';
import {
  BalanceCheckResponse,
  CreditStatsResponse,
  HoldResponse,
  HoldStatus,
  PageResponse,
  ProblemDetailError,
  TransactionResponse,
  TransactionType,
  WalletResponse,
  WalletStatus,
  WalletSummaryResponse
} from '../models/credit.models';

@Injectable({ providedIn: 'root' })
export class CreditService {
  private readonly http = inject(HttpClient);
  private readonly base = environment.apiBaseUrl;

  getMyWallet(): Observable<WalletResponse> {
    return this.http.get<WalletResponse>(`${this.base}/me`);
  }

  getMySummary(): Observable<WalletSummaryResponse> {
    return this.http.get<WalletSummaryResponse>(`${this.base}/me/summary`);
  }

  checkMyBalance(amount: number): Observable<BalanceCheckResponse> {
    return this.http.get<BalanceCheckResponse>(`${this.base}/me/check`, {
      params: new HttpParams().set('amount', amount.toFixed(2))
    });
  }

  getMyTransactions(filters: {
    type?: TransactionType | '';
    exchangeId?: number | null;
    startDate?: string;
    endDate?: string;
    page?: number;
    size?: number;
  }): Observable<PageResponse<TransactionResponse>> {
    let params = new HttpParams()
      .set('page', String(filters.page ?? 0))
      .set('size', String(filters.size ?? 10));
    if (filters.type) params = params.set('type', filters.type);
    if (filters.exchangeId) params = params.set('exchangeId', String(filters.exchangeId));
    if (filters.startDate) params = params.set('startDate', filters.startDate);
    if (filters.endDate) params = params.set('endDate', filters.endDate);
    return this.http.get<PageResponse<TransactionResponse>>(`${this.base}/me/transactions`, { params });
  }

  getMyHolds(status?: HoldStatus | ''): Observable<HoldResponse[]> {
    let params = new HttpParams();
    if (status) params = params.set('status', status);
    return this.http.get<HoldResponse[]>(`${this.base}/me/holds`, { params });
  }

  getHoldByExchangeId(exchangeId: number): Observable<HoldResponse> {
    return this.http.get<HoldResponse>(`${this.base}/holds/${exchangeId}`);
  }

  releaseHold(exchangeId: number, eventId: string): Observable<HoldResponse> {
    return this.http.post<HoldResponse>(`${this.base}/holds/${exchangeId}/release`, { eventId });
  }

  refundHold(exchangeId: number, eventId: string): Observable<HoldResponse> {
    return this.http.post<HoldResponse>(`${this.base}/holds/${exchangeId}/refund`, { eventId });
  }

  // ---- Administration ----

  getAdminStats(): Observable<CreditStatsResponse> {
    return this.http.get<CreditStatsResponse>(`${this.base}/admin/stats`);
  }

  listWallets(filters: {
    status?: WalletStatus | '';
    search?: string;
    page?: number;
    size?: number;
  }): Observable<PageResponse<WalletResponse>> {
    let params = new HttpParams()
      .set('page', String(filters.page ?? 0))
      .set('size', String(filters.size ?? 10));
    if (filters.status) params = params.set('status', filters.status);
    if (filters.search?.trim()) params = params.set('search', filters.search.trim());
    return this.http.get<PageResponse<WalletResponse>>(`${this.base}/admin/wallets`, { params });
  }

  createWallet(userId: string, initialCredits?: number | null): Observable<WalletResponse> {
    return this.http.post<WalletResponse>(`${this.base}/admin/wallets`, {
      userId: userId.trim(),
      initialCredits: initialCredits ?? null
    });
  }

  getWalletTransactions(userId: string, page = 0, size = 10): Observable<PageResponse<TransactionResponse>> {
    const params = new HttpParams().set('page', String(page)).set('size', String(size));
    return this.http.get<PageResponse<TransactionResponse>>(
      `${this.base}/admin/wallets/${encodeURIComponent(userId)}/transactions`,
      { params }
    );
  }

  updateWalletStatus(userId: string, status: WalletStatus, reason?: string): Observable<WalletResponse> {
    return this.http.patch<WalletResponse>(`${this.base}/admin/wallets/${encodeURIComponent(userId)}/status`, {
      status,
      reason: reason?.trim() || null
    });
  }

  closeWallet(userId: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/admin/wallets/${encodeURIComponent(userId)}`);
  }

  topupWallet(userId: string, amount: number, description?: string): Observable<WalletResponse> {
    return this.http.post<WalletResponse>(`${this.base}/admin/wallets/${encodeURIComponent(userId)}/topup`, {
      amount,
      eventId: `ui-topup-${crypto.randomUUID()}`,
      description: description?.trim() || 'Ajustement administrateur (+)'
    });
  }

  deductWallet(userId: string, amount: number, description?: string): Observable<WalletResponse> {
    return this.http.post<WalletResponse>(`${this.base}/admin/wallets/${encodeURIComponent(userId)}/deduct`, {
      amount,
      eventId: `ui-deduct-${crypto.randomUUID()}`,
      description: description?.trim() || 'Ajustement administrateur (-)'
    });
  }

  formatError(err: unknown): string {
    if (err instanceof HttpErrorResponse) {
      if (err.status === 0) {
        return 'API Gateway (http://localhost:8090) ou credit-service inaccessible.';
      }
      if (err.status === 401) {
        return 'Session expirée ou non authentifiée (401). Veuillez vous reconnecter.';
      }
      const problem = err.error as ProblemDetailError | null;
      if (problem && typeof problem === 'object') {
        const fieldErrors = problem.errors
          ? Object.entries(problem.errors)
              .map(([k, v]) => `${k}: ${v}`)
              .join(' | ')
          : '';
        return [problem.title, problem.detail, fieldErrors].filter(Boolean).join(' — ');
      }
      return `Erreur HTTP ${err.status} (${err.statusText})`;
    }
    return 'Une erreur inattendue est survenue.';
  }
}
