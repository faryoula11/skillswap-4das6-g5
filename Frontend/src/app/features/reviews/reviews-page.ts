import { DatePipe, DecimalPipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Observable, catchError, forkJoin, of } from 'rxjs';
import { ActivatedRoute } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { MemberNames } from '../../core/members/member-names';
import { Exchange } from '../exchange/exchange.models';
import { ExchangeService } from '../exchange/exchange.service';
import { Review, ReviewsService, reviewError } from './reviews.service';

@Component({
  selector: 'app-reviews-page',
  imports: [FormsModule, DatePipe, DecimalPipe],
  templateUrl: './reviews-page.html',
  styleUrl: './reviews-page.scss',
})
export class ReviewsPage {
  private readonly api = inject(ReviewsService);
  private readonly exchanges = inject(ExchangeService);
  private readonly userId = inject(AuthService).user()?.id ?? '';
  /** Échange à noter, passé par « Noter cet échange » (?exchange=12). */
  private readonly requestedExchange = Number(inject(ActivatedRoute).snapshot.queryParamMap.get('exchange')) || null;

  private readonly members = inject(MemberNames);
  private readonly skills = signal(new Map<number, string>());
  readonly loading = signal(true);
  readonly saving = signal(false);
  readonly error = signal('');
  readonly given = signal<Review[]>([]);
  readonly received = signal<Review[]>([]);
  readonly average = signal(0);
  private readonly completed = signal<Exchange[]>([]);
  /** Échanges terminés que je n'ai pas encore notés. */
  readonly toReview = computed(() =>
    this.completed().filter(e => !this.given().some(r => r.exchangeId === e.id)));

  // Formulaire : ajout d'un avis, ou modification si editingId est rempli.
  exchangeId: number | null = null;
  editingId: number | null = null;
  rating = 5;
  comment = '';

  constructor() {
    this.load();
  }

  /** Nom affiché d'un membre (jamais son identifiant Keycloak). */
  memberName(userId: string): string {
    return this.members.label(userId);
  }

  skillName(exchangeId: number): string {
    const skillId = this.completed().find(e => e.id === exchangeId)?.skillId;
    return (skillId && this.skills().get(skillId)) || 'Compétence non précisée';
  }

  stars(note: number): string {
    const full = Math.round(note);
    return '★'.repeat(full) + '☆'.repeat(5 - full);
  }

  private loadSkills(exchanges: Exchange[]): void {
    for (const skillId of new Set(exchanges.map(e => e.skillId))) {
      if (!skillId) continue;
      this.exchanges.getSkill(skillId).pipe(catchError(() => of(null))).subscribe(skill => {
        if (skill) this.skills.update(map => new Map(map).set(skillId, skill.name));
      });
    }
  }

  load(): void {
    this.loading.set(true);
    this.error.set('');
    forkJoin({
      given: this.api.getGiven(this.userId),
      received: this.api.getReceived(this.userId),
      average: this.api.getAverage(this.userId),
      mine: this.exchanges.getMine(),
      partners: this.exchanges.getPartners(),
    }).subscribe({
      next: ({ given, received, average, mine, partners }) => {
        this.members.add(partners.map(p => ({
          userId: p.keycloakId,
          name: [p.firstName, p.lastName].filter(Boolean).join(' '),
        })));
        this.given.set(given);
        this.received.set(received);
        this.average.set(average);
        this.completed.set(mine.filter(e => e.status === 'COMPLETED'));
        if (this.requestedExchange && this.toReview().some(e => e.id === this.requestedExchange)) {
          this.exchangeId = this.requestedExchange;
        }
        this.loading.set(false);
        this.loadSkills(this.completed());
      },
      error: (err: HttpErrorResponse) => {
        this.error.set(reviewError(err));
        this.loading.set(false);
      },
    });
  }

  partnerId(e: Exchange): string {
    return (e.requesterKeycloakId === this.userId ? e.receiverKeycloakId : e.requesterKeycloakId) ?? '';
  }

  edit(review: Review): void {
    this.editingId = review.id;
    this.rating = review.rating;
    this.comment = review.comment ?? '';
  }

  reset(): void {
    this.editingId = null;
    this.exchangeId = null;
    this.rating = 5;
    this.comment = '';
  }

  save(): void {
    const input = { rating: Number(this.rating), comment: this.comment.trim() };
    const exchange = this.toReview().find(e => e.id === Number(this.exchangeId));
    const request = this.editingId
      ? this.api.update(this.editingId, input)
      : exchange && this.api.create({ ...input, exchangeId: exchange.id, reviewedId: this.partnerId(exchange) });
    if (!request) return;
    this.run(request);
  }

  remove(review: Review): void {
    if (window.confirm('Supprimer cet avis ?')) this.run(this.api.delete(review.id));
  }

  private run(request: Observable<unknown>): void {
    this.saving.set(true);
    request.subscribe({
      next: () => {
        this.saving.set(false);
        this.reset();
        this.load();
      },
      error: (err: HttpErrorResponse) => {
        this.saving.set(false);
        this.error.set(reviewError(err));
      },
    });
  }
}
