import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { Review, ReviewsService } from './reviews.service';

/** Carte « Mes avis » de l'accueil : moyenne des avis reçus. */
@Component({
  selector: 'app-rating-card',
  imports: [RouterLink],
  template: `
    <a routerLink="/avis" class="card card-interactive">
      <div>
        <h2>Mes avis</h2>
        @if (failed()) {
          <p>Note indisponible pour le moment</p>
        } @else if (!reviews()) {
          <p>Chargement…</p>
        } @else if (!reviews()!.length) {
          <p>Pas encore d'avis</p>
        } @else {
          <p><span class="stars" aria-hidden="true">{{ stars() }}</span> {{ average().toFixed(1) }} sur 5 · {{ reviews()!.length }} avis</p>
        }
      </div>
      <span class="arrow" aria-hidden="true">→</span>
    </a>`,
  styles: `
    :host, a { display: block; }
    a { display: flex; align-items: center; justify-content: space-between; gap: 10px; }
    h2 { font-size: 1.4rem; letter-spacing: -.045em; margin: 0; }
    p { margin: 5px 0 0; color: var(--color-muted); font-size: .91rem; }
    .stars { color: #e8a000; font-size: 1.15rem; }
    .arrow { border: 1px solid var(--color-border); border-radius: 50%; width: 34px; height: 34px; flex: 0 0 34px;
      display: grid; place-items: center; font-size: 1.22rem; }
  `,
})
export class RatingCard {
  readonly reviews = signal<Review[] | null>(null);
  readonly failed = signal(false);
  readonly average = computed(() => {
    const list = this.reviews() ?? [];
    return list.reduce((sum, r) => sum + r.rating, 0) / (list.length || 1);
  });
  readonly stars = computed(() => {
    const full = Math.round(this.average());
    return '★'.repeat(full) + '☆'.repeat(5 - full);
  });

  constructor() {
    inject(ReviewsService).getReceived(inject(AuthService).user()?.id ?? '').subscribe({
      next: list => this.reviews.set(list),
      error: () => this.failed.set(true),
    });
  }
}
