import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import {
  Answer, ExchangeOption, ForumReport, ForumRules, ForumStats, PageResponse, SkillOption, Topic, TopicQuery, TopicRequest,
} from './forum.models';

const PAGE_SIZE = 10;

/** Appels du forum ; le JWT est ajouté par authInterceptor. Les lectures sont publiques. */
@Injectable({ providedIn: 'root' })
export class ForumService {
  private readonly http = inject(HttpClient);

  getStats(): Observable<ForumStats> {
    return this.http.get<ForumStats>('/api/forum/stats');
  }

  /** Le fil : seuls les filtres utiles sont envoyés. */
  getTopics(query: TopicQuery): Observable<PageResponse<Topic>> {
    const params: Record<string, string | number> = { page: query.page, size: PAGE_SIZE };
    if (query.view !== 'ALL') params['view'] = query.view;
    if (query.author !== 'ANYONE') params['author'] = query.author;
    if (query.sort !== 'RECENT') params['sort'] = query.sort;
    if (query.skillId) params['skillId'] = query.skillId;
    if (query.q.trim()) params['q'] = query.q.trim();
    return this.http.get<PageResponse<Topic>>('/api/forum/topics', { params });
  }

  getTopic(id: number): Observable<Topic> {
    return this.http.get<Topic>(`/api/forum/topics/${id}`);
  }

  getAnswers(topicId: number): Observable<PageResponse<Answer>> {
    return this.http.get<PageResponse<Answer>>(`/api/forum/topics/${topicId}/answers`, { params: { size: 50 } });
  }

  createTopic(request: TopicRequest): Observable<Topic> {
    return this.http.post<Topic>('/api/forum/topics', request);
  }

  closeTopic(id: number): Observable<Topic> {
    return this.http.patch<Topic>(`/api/forum/topics/${id}/close`, null);
  }

  deleteTopic(id: number): Observable<void> {
    return this.http.delete<void>(`/api/forum/topics/${id}`);
  }

  rules(): Observable<ForumRules> {
    return this.http.get<ForumRules>('/api/forum/rules');
  }

  addAnswer(topicId: number, content: string): Observable<Answer> {
    return this.http.post<Answer>(`/api/forum/topics/${topicId}/answers`, { content });
  }

  deleteAnswer(id: number): Observable<void> {
    return this.http.delete<void>(`/api/forum/answers/${id}`);
  }

  acceptAnswer(id: number): Observable<Answer> {
    return this.http.patch<Answer>(`/api/forum/answers/${id}/accept`, null);
  }

  vote(id: number, value: 1 | -1): Observable<Answer> {
    return this.http.put<Answer>(`/api/forum/answers/${id}/vote`, { value });
  }

  report(targetType: 'TOPIC' | 'ANSWER', targetId: number, reason: string): Observable<unknown> {
    return this.http.post('/api/forum/reports', { targetType, targetId, reason });
  }

  /** Signalements en attente (administrateurs). */
  getPendingReports(): Observable<PageResponse<ForumReport>> {
    return this.http.get<PageResponse<ForumReport>>('/api/forum/admin/reports', { params: { status: 'PENDING', size: 50 } });
  }

  /** Traite un signalement : removeContent supprime le sujet ou la réponse signalé. */
  decideReport(id: number, accepted: boolean, removeContent: boolean): Observable<ForumReport> {
    return this.http.patch<ForumReport>(`/api/forum/admin/reports/${id}`, { accepted, removeContent });
  }

  /** Catalogue public de skill-service, pour choisir la compétence d'une question. */
  getSkills(): Observable<SkillOption[]> {
    return this.http
      .get<PageResponse<SkillOption>>('/api/skills', { params: { page: 0, size: 100 } })
      .pipe(map(page => [...page.content].sort((a, b) => a.name.localeCompare(b.name, 'fr'))));
  }

  /** Mes échanges (exchange-service), pour lier une question à une séance. */
  getMyExchanges(): Observable<ExchangeOption[]> {
    return this.http.get<ExchangeOption[]>('/api/exchanges/my');
  }
}

/** Message lisible à partir d'une erreur HTTP (format Problem Details du forum). */
export function errorMessage(error: unknown, fallback: string): string {
  if (error instanceof HttpErrorResponse) {
    if (error.status === 0) return 'Le serveur ne répond pas. Réessaie dans un instant.';
    if (error.status === 401) return 'Connecte-toi pour continuer.';
    const detail = (error.error as { detail?: unknown } | null)?.detail;
    if (typeof detail === 'string' && detail.trim()) return detail;
    if (error.status === 503) return 'Un service ne répond pas pour le moment. Réessaie dans un instant.';
  }
  return fallback;
}
