import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { CreditService } from '../../services/credit.service';
import { PageResponse, TransactionResponse, TransactionType } from '../../models/credit.models';

@Component({
  selector: 'app-transactions-page',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <section class="page">
      <div class="page-header">
        <div>
          <h1>Historique des Transactions</h1>
          <p class="subtitle">Journal immuable de tous vos mouvements de crédits</p>
        </div>
      </div>

      <form class="card filter-bar" (ngSubmit)="search(0)">
        <select [(ngModel)]="typeFilter" name="type">
          <option value="">Tous les types</option>
          @for (t of transactionTypes; track t) {
            <option [value]="t">{{ t }}</option>
          }
        </select>
        <input type="number" [(ngModel)]="exchangeIdFilter" name="exchangeId" placeholder="ID Échange" />
        <input type="date" [(ngModel)]="startDate" name="startDate" />
        <input type="date" [(ngModel)]="endDate" name="endDate" />
        <button class="btn btn-primary" type="submit">Filtrer</button>
        <button class="btn btn-secondary" type="button" (click)="resetFilters()">Réinitialiser</button>
      </form>

      @if (error()) {
        <div class="alert alert-error">{{ error() }}</div>
      }

      <div class="card">
        @if (loading()) {
          <p class="empty">Chargement...</p>
        } @else if (pageData()?.content?.length === 0) {
          <p class="empty">Aucune transaction trouvée pour ces critères.</p>
        } @else {
          <div class="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Date</th>
                  <th>Type</th>
                  <th>Échange</th>
                  <th>Montant</th>
                  <th>Solde après</th>
                  <th>Statut</th>
                  <th>Description</th>
                </tr>
              </thead>
              <tbody>
                @for (tx of pageData()?.content ?? []; track tx.id) {
                  <tr>
                    <td>{{ tx.createdAt | date:'dd/MM/yyyy HH:mm' }}</td>
                    <td><span class="tx-type">{{ tx.type }}</span></td>
                    <td>{{ tx.exchangeId ? '#' + tx.exchangeId : '—' }}</td>
                    <td><strong>{{ tx.amount | number:'1.2-2' }} cr</strong></td>
                    <td>{{ tx.balanceAfter | number:'1.2-2' }} cr</td>
                    <td><span class="badge">{{ tx.status }}</span></td>
                    <td>{{ tx.description || '—' }}</td>
                  </tr>
                }
              </tbody>
            </table>
          </div>

          @if (pageData(); as p) {
            <div class="pagination">
              <button class="btn btn-secondary" [disabled]="p.first" (click)="search(p.number - 1)">Précédent</button>
              <span>Page {{ p.number + 1 }} / {{ p.totalPages || 1 }} ({{ p.totalElements }} résultats)</span>
              <button class="btn btn-secondary" [disabled]="p.last" (click)="search(p.number + 1)">Suivant</button>
            </div>
          }
        }
      </div>
    </section>
  `
})
export class TransactionsPageComponent implements OnInit {
  private readonly creditService = inject(CreditService);

  readonly transactionTypes: TransactionType[] = [
    'WELCOME_BONUS',
    'HOLD',
    'TRANSFER_IN',
    'TRANSFER_OUT',
    'REFUND',
    'ADMIN_ADJUSTMENT'
  ];

  readonly loading = signal(false);
  readonly error = signal<string | null>(null);
  readonly pageData = signal<PageResponse<TransactionResponse> | null>(null);

  typeFilter: TransactionType | '' = '';
  exchangeIdFilter: number | null = null;
  startDate = '';
  endDate = '';

  ngOnInit(): void {
    this.search(0);
  }

  search(page: number): void {
    this.loading.set(true);
    this.error.set(null);
    this.creditService
      .getMyTransactions({
        type: this.typeFilter,
        exchangeId: this.exchangeIdFilter,
        startDate: this.startDate || undefined,
        endDate: this.endDate || undefined,
        page,
        size: 10
      })
      .subscribe({
        next: (data) => {
          this.pageData.set(data);
          this.loading.set(false);
        },
        error: (err) => {
          this.error.set(this.creditService.formatError(err));
          this.loading.set(false);
        }
      });
  }

  resetFilters(): void {
    this.typeFilter = '';
    this.exchangeIdFilter = null;
    this.startDate = '';
    this.endDate = '';
    this.search(0);
  }
}
