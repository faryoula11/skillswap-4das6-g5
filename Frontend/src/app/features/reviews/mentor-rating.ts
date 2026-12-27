import { Component, computed, inject, input, signal } from '@angular/core';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { catchError, map, of, startWith, switchMap } from 'rxjs';
import { Review, ReviewsService } from './reviews.service';

/** Note d'un mentor dans Découvrir ; les commentaires s'ouvrent au clic. */
@Component({
  selector: 'app-mentor-rating',
  template: `
    @if (reviews(); as list) {
      @if (list.length) {
        <p><span class="stars" aria-hidden="true">{{ stars(average()) }}</span> {{ average().toFixed(1) }} sur 5 ({{ list.length }} avis)</p>
        <button type="button" class="button button-secondary" [attr.aria-expanded]="open()" (click)="open.set(!open())">
          {{ open() ? 'Masquer les avis' : 'Voir les avis' }}
        </button>
        @if (open()) {
          <ul>
            @for (r of list; track r.id) {
              <li><span class="stars" role="img" [attr.aria-label]="r.rating + ' sur 5'">{{ stars(r.rating) }}</span> {{ r.comment || 'Sans commentaire' }}</li>
            }
          </ul>
        }
      } @else {
        <p>Pas encore d'avis</p>
      }
    } @else if (reviews() === null) {
      <p>Note indisponible</p>
    }`,
  styles: `
    :host { display: block; }
    p { margin: 6px 0; font-size: .91rem; }
    ul { list-style: none; margin: 8px 0 0; padding: 0; font-size: .88rem; }
    li { margin-top: 4px; }
    .stars { color: #e8a000; }
  `,
})
export class MentorRating {
  private readonly api = inject(ReviewsService);
  readonly userId = input.required<string>();
  readonly open = signal(false);
  /** undefined : chargement ; null : service indisponible. */
  readonly reviews = toSignal<Review[] | null | undefined>(toObservable(this.userId).pipe(
    switchMap(id => this.api.getReceived(id).pipe(
      map(list => list as Review[] | null), catchError(() => of(null)), startWith(undefined)))));
  readonly average = computed(() => {
    const list = this.reviews() ?? [];
    return list.reduce((sum, r) => sum + r.rating, 0) / (list.length || 1);
  });

  stars(note: number): string {
    const full = Math.round(note);
    return '★'.repeat(full) + '☆'.repeat(5 - full);
  }
}
