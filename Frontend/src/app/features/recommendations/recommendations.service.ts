import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

export interface RecommendedSkill {
  readonly skillId: number;
  readonly skillName: string;
  readonly similarPeersCount: number;
  readonly availableMentorsCount: number;
  readonly reason: string;
}

export interface RecommendedTeacher {
  readonly userId: string;
  readonly skillId: number;
  readonly skillName: string;
  readonly level: string;
  readonly averageRating: number;
  readonly completedExchanges: number;
}

export interface GraphStats {
  readonly totalMembers: number;
  readonly totalSkills: number;
  readonly totalOffersRelations: number;
  readonly totalWantsRelations: number;
  readonly totalLearnedRelations: number;
  readonly totalRatedRelations: number;
}

@Injectable({ providedIn: 'root' })
export class RecommendationsService {
  private readonly http = inject(HttpClient);

  getRecommendedSkills(limit = 6): Observable<RecommendedSkill[]> {
    return this.http.get<RecommendedSkill[]>('/api/recommendations/skills', {
      params: { limit },
    });
  }

  getRecommendedTeachers(skillId: number, limit = 6): Observable<RecommendedTeacher[]> {
    return this.http.get<RecommendedTeacher[]>('/api/recommendations/teachers', {
      params: { skillId, limit },
    });
  }

  getGraphStats(): Observable<GraphStats> {
    return this.http.get<GraphStats>('/api/recommendations/stats');
  }
}

export function recommendationError(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    if (error.status === 503) {
      return 'Les recommandations sont momentanément indisponibles. Réessaie dans un instant.';
    }
    if (error.status === 401) return 'Connecte-toi pour voir tes recommandations personnalisées.';
    if (error.status === 403) return 'Accès réservé aux administrateurs.';
    const body = error.error as { detail?: string } | null;
    if (body?.detail) return body.detail;
  }
  return 'Le service de recommandation est indisponible pour le moment.';
}
