import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { CreditService } from '../../services/credit.service';
import { HoldResponse, HoldStatus } from '../../models/credit.models';

@Component({
  selector: 'app-holds-page',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <section class="page">
      <div class="page-header">
        <div>
          <h1>Réservations &amp; Escrow</h1>
          <p class="subtitle">Suivi des crédits bloqués lors des échanges acceptés</p>
        </div>
        <div class="inline-form">
          <select [(ngModel)]="statusFilter" (ngModelChange)="loadHolds()">
            <option value="">Tous les statuts</option>
            <option value="HELD">HELD (En cours)</option>
            <option value="RELEASED">RELEASED (Transférés)</option>
            <option value="REFUNDED">REFUNDED (Remboursés)</option>
          </select>
        </div>
      </div>

      @if (error()) {
        <div class="alert alert-error">{{ error() }}</div>
      }
      @if (success()) {
        <div class="alert alert-success">{{ success() }}</div>
      }

      <div class="card">
        @if (loading()) {
          <p class="empty">Chargement...</p>
        } @else if (holds().length === 0) {
          <p class="empty">Aucune réservation trouvée.</p>
        } @else {
          <div class="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Échange</th>
                  <th>Apprenant</th>
                  <th>Enseignant</th>
                  <th>Montant</th>
                  <th>Statut</th>
                  <th>Créé le</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                @for (h of holds(); track h.id) {
                  <tr>
                    <td><strong>#{{ h.exchangeId }}</strong></td>
                    <td><code>{{ h.learnerUserId }}</code></td>
                    <td><code>{{ h.providerUserId }}</code></td>
                    <td><strong>{{ h.amount | number:'1.2-2' }} cr</strong></td>
                    <td><span class="badge" [class]="'badge-' + h.status.toLowerCase()">{{ h.status }}</span></td>
                    <td>{{ h.createdAt | date:'dd/MM/yyyy HH:mm' }}</td>
                    <td>
                      @if (h.status === 'HELD') {
                        <div class="btn-group">
                          <button class="btn btn-sm btn-primary" (click)="release(h.exchangeId)">Libérer</button>
                          <button class="btn btn-sm btn-secondary" (click)="refund(h.exchangeId)">Rembourser</button>
                        </div>
                      } @else {
                        <span class="muted">Résolu {{ h.resolvedAt | date:'dd/MM HH:mm' }}</span>
                      }
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        }
      </div>
    </section>
  `
})
export class HoldsPageComponent implements OnInit {
  private readonly creditService = inject(CreditService);

  readonly loading = signal(false);
  readonly error = signal<string | null>(null);
  readonly success = signal<string | null>(null);
  readonly holds = signal<HoldResponse[]>([]);

  statusFilter: HoldStatus | '' = '';

  ngOnInit(): void {
    this.loadHolds();
  }

  loadHolds(): void {
    this.loading.set(true);
    this.error.set(null);
    this.creditService.getMyHolds(this.statusFilter).subscribe({
      next: (data) => {
        this.holds.set(data);
        this.loading.set(false);
      },
      error: (err) => {
        this.error.set(this.creditService.formatError(err));
        this.loading.set(false);
      }
    });
  }

  release(exchangeId: number): void {
    this.error.set(null);
    this.success.set(null);
    this.creditService.releaseHold(exchangeId, `ui-rel-${crypto.randomUUID()}`).subscribe({
      next: () => {
        this.success.set(`Échange #${exchangeId} libéré : crédits transférés à l'enseignant.`);
        this.loadHolds();
      },
      error: (err) => this.error.set(this.creditService.formatError(err))
    });
  }

  refund(exchangeId: number): void {
    this.error.set(null);
    this.success.set(null);
    this.creditService.refundHold(exchangeId, `ui-ref-${crypto.randomUUID()}`).subscribe({
      next: () => {
        this.success.set(`Échange #${exchangeId} remboursé à l'apprenant.`);
        this.loadHolds();
      },
      error: (err) => this.error.set(this.creditService.formatError(err))
    });
  }
}
