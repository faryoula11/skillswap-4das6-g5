import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

export interface Review {
  id: number;
  exchangeId: number;
  reviewerId: string;
  reviewedId: string;
  rating: number;
  comment: string | null;
  createdAt: string;
}
export interface ReviewInput { rating: number; comment: string; }

/** Appels de la page Avis ; le JWT est ajouté par authInterceptor. */
@Injectable({ providedIn: 'root' })
export class ReviewsService {
  private readonly http = inject(HttpClient);

  getGiven(userId: string): Observable<Review[]> {
    return this.http.get<Review[]>(`/api/reviews/user/${userId}/given`);
  }
  getReceived(userId: string): Observable<Review[]> {
    return this.http.get<Review[]>(`/api/reviews/user/${userId}/received`);
  }
  getAverage(userId: string): Observable<number> {
    return this.http.get<number>(`/api/reviews/user/${userId}/average`);
  }
  create(input: ReviewInput & { exchangeId: number; reviewedId: string }): Observable<Review> {
    return this.http.post<Review>('/api/reviews', input);
  }
  update(id: number, input: ReviewInput): Observable<Review> {
    return this.http.put<Review>(`/api/reviews/${id}`, input);
  }
  delete(id: number): Observable<void> {
    return this.http.delete<void>(`/api/reviews/${id}`);
  }
}

export function reviewError(error: HttpErrorResponse): string {
  return error.error?.error ?? 'Le service des avis ne répond pas. Réessaie dans un instant.';
}
