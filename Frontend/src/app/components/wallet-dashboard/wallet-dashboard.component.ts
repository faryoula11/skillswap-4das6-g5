import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { CreditService } from '../../services/credit.service';
import {
  BalanceCheckResponse,
  HoldResponse,
  TransactionResponse,
  WalletSummaryResponse
} from '../../models/credit.models';

@Component({
  selector: 'app-wallet-dashboard',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  template: `
    <section class="page">
      <div class="page-header">
        <div>
          <h1>Mon Portefeuille Crédits-Temps</h1>
          <p class="subtitle">1 heure enseignée = 1 crédit gagné &middot; 1 heure apprise = 1 crédit dépensé</p>
        </div>
        <button class="btn btn-secondary" (click)="loadDashboard()" [disabled]="loading()">
          {{ loading() ? 'Actualisation...' : 'Actualiser' }}
        </button>
      </div>

      @if (error()) {
        <div class="alert alert-error">{{ error() }}</div>
      }

      @if (summary(); as s) {
        @if (s.lowBalance) {
          <div class="alert alert-warning">
            <strong>Solde faible :</strong> votre solde disponible ({{ s.availableBalance | number:'1.2-2' }} crédits)
            est inférieur ou égal au seuil de {{ s.lowBalanceThreshold | number:'1.2-2' }} crédit(s).
            Enseignez une compétence pour gagner de nouveaux crédits !
          </div>
        }

        <div class="kpi-grid">
          <div class="kpi-card primary">
            <span class="kpi-label">Solde disponible</span>
            <strong class="kpi-value">{{ s.availableBalance | number:'1.2-2' }} cr</strong>
            <span class="badge" [class]="'badge-' + s.status.toLowerCase()">{{ s.status }}</span>
          </div>
          <div class="kpi-card">
            <span class="kpi-label">Bloqués en escrow</span>
            <strong class="kpi-value">{{ s.heldBalance | number:'1.2-2' }} cr</strong>
            <span class="kpi-hint">{{ s.activeHoldsCount }} échange(s) en cours</span>
          </div>
          <div class="kpi-card">
            <span class="kpi-label">Total gagné</span>
            <strong class="kpi-value success">+{{ s.totalEarned | number:'1.2-2' }} cr</strong>
            <span class="kpi-hint">Inclut le bonus de bienvenue</span>
          </div>
          <div class="kpi-card">
            <span class="kpi-label">Total dépensé</span>
            <strong class="kpi-value">{{ s.totalSpent | number:'1.2-2' }} cr</strong>
            <span class="kpi-hint">Total global : {{ s.totalBalance | number:'1.2-2' }} cr</span>
          </div>
        </div>

        <div class="card check-card">
          <h3>Simuler une demande d'échange (vérification de solde)</h3>
          <div class="inline-form">
            <label>
              Crédits nécessaires (heures) :
              <input type="number" min="0.5" step="0.5" [(ngModel)]="checkAmount" />
            </label>
            <button class="btn btn-primary" (click)="runBalanceCheck()">Vérifier</button>
          </div>
          @if (checkResult(); as c) {
            <p class="check-result" [class.ok]="c.sufficient" [class.ko]="!c.sufficient">
              {{ c.sufficient
                ? 'Solde suffisant : vous pouvez demander un échange de ' + c.requiredAmount + ' crédit(s).'
                : 'Solde insuffisant : ' + c.availableBalance + ' disponible(s) pour ' + c.requiredAmount + ' requis.' }}
            </p>
          }
        </div>
      }

      <div class="two-cols">
        <div class="card">
          <div class="card-header">
            <h3>Réservations actives (Escrow)</h3>
            <a routerLink="/holds" class="link">Tout voir &rarr;</a>
          </div>
          @if (activeHolds().length === 0) {
            <p class="empty">Aucun crédit bloqué actuellement.</p>
          } @else {
            <ul class="list">
              @for (h of activeHolds(); track h.id) {
                <li class="list-item">
                  <div>
                    <strong>Échange #{{ h.exchangeId }}</strong>
                    <div class="muted">Apprenant: {{ h.learnerUserId }} &rarr; Enseignant: {{ h.providerUserId }}</div>
                  </div>
                  <span class="amount-pill">{{ h.amount | number:'1.2-2' }} cr</span>
                </li>
              }
            </ul>
          }
        </div>

        <div class="card">
          <div class="card-header">
            <h3>Dernières transactions</h3>
            <a routerLink="/transactions" class="link">Historique complet &rarr;</a>
          </div>
          @if (recentTransactions().length === 0) {
            <p class="empty">Aucune transaction enregistrée.</p>
          } @else {
            <ul class="list">
              @for (tx of recentTransactions(); track tx.id) {
                <li class="list-item">
                  <div>
                    <span class="tx-type">{{ tx.type }}</span>
                    <div class="muted">{{ tx.description || '—' }}</div>
                  </div>
                  <div class="tx-right">
                    <strong>{{ tx.amount | number:'1.2-2' }} cr</strong>
                    <div class="muted">Solde : {{ tx.balanceAfter | number:'1.2-2' }}</div>
                  </div>
                </li>
              }
            </ul>
          }
        </div>
      </div>
    </section>
  `
})
export class WalletDashboardComponent implements OnInit {
  private readonly creditService = inject(CreditService);

  readonly loading = signal(false);
  readonly error = signal<string | null>(null);
  readonly summary = signal<WalletSummaryResponse | null>(null);
  readonly activeHolds = signal<HoldResponse[]>([]);
  readonly recentTransactions = signal<TransactionResponse[]>([]);
  readonly checkResult = signal<BalanceCheckResponse | null>(null);

  checkAmount = 1;

  ngOnInit(): void {
    this.loadDashboard();
  }

  loadDashboard(): void {
    this.loading.set(true);
    this.error.set(null);

    this.creditService.getMySummary().subscribe({
      next: (s) => {
        this.summary.set(s);
        this.loading.set(false);
      },
      error: (err) => {
        this.error.set(this.creditService.formatError(err));
        this.loading.set(false);
      }
    });

    this.creditService.getMyHolds('HELD').subscribe({
      next: (holds) => this.activeHolds.set(holds.slice(0, 5)),
      error: () => {}
    });

    this.creditService.getMyTransactions({ page: 0, size: 5 }).subscribe({
      next: (page) => this.recentTransactions.set(page.content),
      error: () => {}
    });
  }

  runBalanceCheck(): void {
    if (!this.checkAmount || this.checkAmount <= 0) return;
    this.creditService.checkMyBalance(this.checkAmount).subscribe({
      next: (res) => this.checkResult.set(res),
      error: (err) => this.error.set(this.creditService.formatError(err))
    });
  }
}
