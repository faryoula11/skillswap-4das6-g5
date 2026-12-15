import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { CreditService } from '../../services/credit.service';
import {
  CreditStatsResponse,
  PageResponse,
  TransactionResponse,
  WalletResponse,
  WalletStatus
} from '../../models/credit.models';

@Component({
  selector: 'app-admin-page',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <section class="page">
      <div class="page-header">
        <div>
          <h1>Administration des Crédits</h1>
          <p class="subtitle">Supervision des portefeuilles, ajustements manuels et modération (ADMIN / credit_admin)</p>
        </div>
        <button class="btn btn-secondary" (click)="refreshAll()">Actualiser</button>
      </div>

      @if (error()) {
        <div class="alert alert-error">{{ error() }}</div>
      }
      @if (success()) {
        <div class="alert alert-success">{{ success() }}</div>
      }

      @if (stats(); as st) {
        <div class="kpi-grid">
          <div class="kpi-card">
            <span class="kpi-label">Portefeuilles</span>
            <strong class="kpi-value">{{ st.totalWallets }}</strong>
            <span class="kpi-hint">{{ st.activeWallets }} actifs &middot; {{ st.frozenWallets }} gelés</span>
          </div>
          <div class="kpi-card">
            <span class="kpi-label">Crédits en circulation</span>
            <strong class="kpi-value">{{ st.totalCirculatingBalance | number:'1.2-2' }} cr</strong>
            <span class="kpi-hint">{{ st.closedWallets }} clôturés</span>
          </div>
          <div class="kpi-card">
            <span class="kpi-label">En escrow (HELD)</span>
            <strong class="kpi-value">{{ st.totalHeldCredits | number:'1.2-2' }} cr</strong>
            <span class="kpi-hint">{{ st.activeHoldsCount }} hold(s) actif(s)</span>
          </div>
          <div class="kpi-card">
            <span class="kpi-label">Transactions</span>
            <strong class="kpi-value">{{ st.totalTransactionsCount }}</strong>
            <span class="kpi-hint">Total journalisé</span>
          </div>
        </div>
      }

      <div class="card">
        <h3>Créer un portefeuille</h3>
        <form class="inline-form" (ngSubmit)="createWallet()">
          <input type="text" [(ngModel)]="newUserId" name="newUserId" placeholder="userId (sub Keycloak)" required />
          <input type="number" step="0.5" min="0" [(ngModel)]="newInitialCredits" name="newInitial" placeholder="Crédits initiaux (défaut: 3)" />
          <button class="btn btn-primary" type="submit">Créer</button>
        </form>
      </div>

      <div class="card">
        <div class="card-header">
          <h3>Portefeuilles membres</h3>
          <form class="inline-form" (ngSubmit)="loadWallets(0)">
            <input type="text" [(ngModel)]="searchText" name="search" placeholder="Rechercher userId..." />
            <select [(ngModel)]="statusFilter" name="statusFilter">
              <option value="">Tous statuts</option>
              <option value="ACTIVE">ACTIVE</option>
              <option value="FROZEN">FROZEN</option>
              <option value="CLOSED">CLOSED</option>
            </select>
            <button class="btn btn-secondary" type="submit">Filtrer</button>
          </form>
        </div>

        <div class="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Utilisateur (userId)</th>
                <th>Solde</th>
                <th>Gagné</th>
                <th>Dépensé</th>
                <th>Statut</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              @for (w of walletsPage()?.content ?? []; track w.id) {
                <tr>
                  <td><code>{{ w.userId }}</code></td>
                  <td><strong>{{ w.balance | number:'1.2-2' }} cr</strong></td>
                  <td>{{ w.totalEarned | number:'1.2-2' }}</td>
                  <td>{{ w.totalSpent | number:'1.2-2' }}</td>
                  <td><span class="badge" [class]="'badge-' + w.status.toLowerCase()">{{ w.status }}</span></td>
                  <td>
                    <div class="btn-group">
                      <button class="btn btn-sm btn-primary" (click)="selectForAdjust(w.userId)">Ajuster</button>
                      @if (w.status === 'ACTIVE') {
                        <button class="btn btn-sm btn-secondary" (click)="setStatus(w.userId, 'FROZEN')">Geler</button>
                      } @else if (w.status === 'FROZEN') {
                        <button class="btn btn-sm btn-secondary" (click)="setStatus(w.userId, 'ACTIVE')">Dégeler</button>
                      }
                      <button class="btn btn-sm btn-secondary" (click)="inspectTransactions(w.userId)">Journal</button>
                      @if (w.status !== 'CLOSED') {
                        <button class="btn btn-sm btn-danger" (click)="closeWallet(w.userId)">Clôturer</button>
                      }
                    </div>
                  </td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      </div>

      @if (adjustUserId()) {
        <div class="card">
          <h3>Ajuster le solde de <code>{{ adjustUserId() }}</code></h3>
          <div class="inline-form">
            <input type="number" step="0.5" min="0.01" [(ngModel)]="adjustAmount" placeholder="Montant" />
            <input type="text" [(ngModel)]="adjustReason" placeholder="Motif (optionnel)" />
            <button class="btn btn-primary" (click)="applyTopup()">+ Créditer</button>
            <button class="btn btn-danger" (click)="applyDeduct()">- Débiter</button>
            <button class="btn btn-secondary" (click)="adjustUserId.set(null)">Fermer</button>
          </div>
        </div>
      }

      @if (inspectedUserId()) {
        <div class="card">
          <div class="card-header">
            <h3>Transactions de <code>{{ inspectedUserId() }}</code></h3>
            <button class="btn btn-sm btn-secondary" (click)="inspectedUserId.set(null)">Fermer</button>
          </div>
          <div class="table-wrap">
            <table>
              <thead>
                <tr><th>Date</th><th>Type</th><th>Montant</th><th>Solde après</th><th>Description</th></tr>
              </thead>
              <tbody>
                @for (tx of inspectedTxs(); track tx.id) {
                  <tr>
                    <td>{{ tx.createdAt | date:'dd/MM/yyyy HH:mm' }}</td>
                    <td><span class="tx-type">{{ tx.type }}</span></td>
                    <td>{{ tx.amount | number:'1.2-2' }} cr</td>
                    <td>{{ tx.balanceAfter | number:'1.2-2' }} cr</td>
                    <td>{{ tx.description || '—' }}</td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        </div>
      }
    </section>
  `
})
export class AdminPageComponent implements OnInit {
  private readonly creditService = inject(CreditService);

  readonly error = signal<string | null>(null);
  readonly success = signal<string | null>(null);
  readonly stats = signal<CreditStatsResponse | null>(null);
  readonly walletsPage = signal<PageResponse<WalletResponse> | null>(null);
  readonly adjustUserId = signal<string | null>(null);
  readonly inspectedUserId = signal<string | null>(null);
  readonly inspectedTxs = signal<TransactionResponse[]>([]);

  newUserId = '';
  newInitialCredits: number | null = null;
  searchText = '';
  statusFilter: WalletStatus | '' = '';
  adjustAmount = 1;
  adjustReason = '';

  ngOnInit(): void {
    this.refreshAll();
  }

  refreshAll(): void {
    this.creditService.getAdminStats().subscribe({
      next: (s) => this.stats.set(s),
      error: (err) => this.error.set(this.creditService.formatError(err))
    });
    this.loadWallets(0);
  }

  loadWallets(page: number): void {
    this.creditService.listWallets({ status: this.statusFilter, search: this.searchText, page, size: 10 }).subscribe({
      next: (p) => this.walletsPage.set(p),
      error: (err) => this.error.set(this.creditService.formatError(err))
    });
  }

  createWallet(): void {
    if (!this.newUserId.trim()) return;
    this.error.set(null);
    this.success.set(null);
    this.creditService.createWallet(this.newUserId, this.newInitialCredits).subscribe({
      next: (w) => {
        this.success.set(`Portefeuille créé pour ${w.userId} (${w.balance} cr).`);
        this.newUserId = '';
        this.newInitialCredits = null;
        this.refreshAll();
      },
      error: (err) => this.error.set(this.creditService.formatError(err))
    });
  }

  selectForAdjust(userId: string): void {
    this.adjustUserId.set(userId);
    this.adjustAmount = 1;
    this.adjustReason = '';
  }

  applyTopup(): void {
    const uid = this.adjustUserId();
    if (!uid) return;
    this.error.set(null);
    this.success.set(null);
    this.creditService.topupWallet(uid, this.adjustAmount, this.adjustReason).subscribe({
      next: (w) => {
        this.success.set(`+${this.adjustAmount} cr ajoutés à ${w.userId}. Nouveau solde : ${w.balance} cr.`);
        this.refreshAll();
      },
      error: (err) => this.error.set(this.creditService.formatError(err))
    });
  }

  applyDeduct(): void {
    const uid = this.adjustUserId();
    if (!uid) return;
    this.error.set(null);
    this.success.set(null);
    this.creditService.deductWallet(uid, this.adjustAmount, this.adjustReason).subscribe({
      next: (w) => {
        this.success.set(`-${this.adjustAmount} cr débités de ${w.userId}. Nouveau solde : ${w.balance} cr.`);
        this.refreshAll();
      },
      error: (err) => this.error.set(this.creditService.formatError(err))
    });
  }

  setStatus(userId: string, status: WalletStatus): void {
    this.error.set(null);
    this.success.set(null);
    this.creditService.updateWalletStatus(userId, status).subscribe({
      next: (w) => {
        this.success.set(`Statut de ${w.userId} mis à jour : ${w.status}.`);
        this.refreshAll();
      },
      error: (err) => this.error.set(this.creditService.formatError(err))
    });
  }

  closeWallet(userId: string): void {
    this.error.set(null);
    this.success.set(null);
    this.creditService.closeWallet(userId).subscribe({
      next: () => {
        this.success.set(`Portefeuille ${userId} clôturé.`);
        this.refreshAll();
      },
      error: (err) => this.error.set(this.creditService.formatError(err))
    });
  }

  inspectTransactions(userId: string): void {
    this.inspectedUserId.set(userId);
    this.creditService.getWalletTransactions(userId, 0, 15).subscribe({
      next: (p) => this.inspectedTxs.set(p.content),
      error: (err) => this.error.set(this.creditService.formatError(err))
    });
  }
}
