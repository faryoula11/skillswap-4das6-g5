import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, catchError, map, of } from 'rxjs';
import { Exchange, Skill } from '../exchange/exchange.models';
import {
  Attempt, AttemptRequest, AttemptResult, Badge, BadgeRequest, Certificate, CertificateVerification, EarnedBadge,
  LearningPageResponse, Progress, Question, QuestionRequest, Quiz, QuizRequest, QuizStatus, QuizSummary, QuizTake,
} from './learning.models';

const QUIZ_PAGE_SIZE = 12;
const ATTEMPT_PAGE_SIZE = 10;
const SKILL_CATALOG_SIZE = 100;

/** Appels de la page Apprentissage ; le JWT est ajouté par authInterceptor. */
@Injectable({ providedIn: 'root' })
export class LearningService {
  private readonly http = inject(HttpClient);

  // Quiz
  getQuizzes(page: number, status?: QuizStatus): Observable<LearningPageResponse<QuizSummary>> {
    const params = { page, size: QUIZ_PAGE_SIZE, ...(status ? { status } : {}) };
    return this.http.get<LearningPageResponse<QuizSummary>>('/api/quizzes', { params });
  }
  getQuiz(id: number): Observable<Quiz> {
    return this.http.get<Quiz>(`/api/quizzes/${id}`);
  }
  createQuiz(request: QuizRequest): Observable<Quiz> {
    return this.http.post<Quiz>('/api/quizzes', request);
  }
  updateQuiz(id: number, request: QuizRequest): Observable<Quiz> {
    return this.http.put<Quiz>(`/api/quizzes/${id}`, request);
  }
  deleteQuiz(id: number): Observable<void> {
    return this.http.delete<void>(`/api/quizzes/${id}`);
  }
  changeQuizStatus(id: number, action: 'publish' | 'archive'): Observable<Quiz> {
    return this.http.patch<Quiz>(`/api/quizzes/${id}/${action}`, null);
  }
  addQuestion(quizId: number, request: QuestionRequest): Observable<Question> {
    return this.http.post<Question>(`/api/quizzes/${quizId}/questions`, request);
  }
  updateQuestion(id: number, request: QuestionRequest): Observable<Question> {
    return this.http.put<Question>(`/api/questions/${id}`, request);
  }
  deleteQuestion(id: number): Observable<void> {
    return this.http.delete<void>(`/api/questions/${id}`);
  }

  // Passer un quiz
  takeQuiz(id: number): Observable<QuizTake> {
    return this.http.get<QuizTake>(`/api/quizzes/${id}/take`);
  }
  submitAttempt(quizId: number, request: AttemptRequest): Observable<AttemptResult> {
    return this.http.post<AttemptResult>(`/api/quizzes/${quizId}/attempts`, request);
  }
  getMyAttempts(page: number): Observable<LearningPageResponse<Attempt>> {
    return this.http.get<LearningPageResponse<Attempt>>('/api/attempts/me', { params: { page, size: ATTEMPT_PAGE_SIZE } });
  }
  getMyProgress(): Observable<Progress[]> {
    return this.http.get<Progress[]>('/api/progress/me');
  }

  // Badges
  getBadges(): Observable<Badge[]> {
    return this.http.get<Badge[]>('/api/badges');
  }
  getMyBadges(): Observable<EarnedBadge[]> {
    return this.http.get<EarnedBadge[]>('/api/badges/me');
  }
  /** Crée le badge, ou le modifie si `id` est donné. */
  saveBadge(request: BadgeRequest, id?: number): Observable<Badge> {
    return id === undefined
      ? this.http.post<Badge>('/api/badges', request)
      : this.http.put<Badge>(`/api/badges/${id}`, request);
  }
  deleteBadge(id: number): Observable<void> {
    return this.http.delete<void>(`/api/badges/${id}`);
  }

  // Certificats
  getMyCertificates(): Observable<Certificate[]> {
    return this.http.get<Certificate[]>('/api/certificates/me');
  }
  getAllCertificates(): Observable<Certificate[]> {
    return this.http.get<Certificate[]>('/api/certificates');
  }
  requestCertificate(attemptId: number): Observable<Certificate> {
    return this.http.post<Certificate>('/api/certificates', { attemptId });
  }
  revokeCertificate(id: number, reason: string): Observable<Certificate> {
    return this.http.patch<Certificate>(`/api/certificates/${id}/revoke`, { reason });
  }
  verifyCertificate(code: string): Observable<CertificateVerification> {
    return this.http.get<CertificateVerification>(`/api/certificates/verify/${encodeURIComponent(code)}`);
  }

  // Autres services. Une panne ne bloque pas l'apprentissage : `null` fait passer à la saisie du numéro.
  getSkills(): Observable<readonly Skill[] | null> {
    return this.http.get<LearningPageResponse<Skill>>('/api/skills', { params: { size: SKILL_CATALOG_SIZE } }).pipe(
      map(({ content }) => content),
      catchError(() => of(null)),
    );
  }
  getCompletedExchanges(): Observable<Exchange[] | null> {
    return this.http.get<Exchange[]>('/api/exchanges/my').pipe(
      map(exchanges => exchanges.filter(({ status }) => status === 'COMPLETED')),
      catchError(() => of(null)),
    );
  }
}

/** Message affichable. Les erreurs métier de learning-service sont des Problem Details (`{ detail, errors }`). */
export function learningError(error: unknown): string {
  const status = error instanceof HttpErrorResponse ? error.status : undefined;
  if (status === 401) return 'Ta session a expiré. Reconnecte-toi pour continuer.';
  if (status === 400 || status === 403 || status === 404 || status === 409) {
    const body = (error as HttpErrorResponse).error as { detail?: unknown; errors?: Record<string, string> } | null;
    const fields = Object.values(body?.errors ?? {});
    if (fields.length) return fields.join(' · ');
    if (typeof body?.detail === 'string' && body.detail) return body.detail;
    return status === 403 ? "Tu n'es pas autorisé à effectuer cette action." : 'Cette action est impossible.';
  }
  return 'Le service est indisponible pour le moment. Réessaie dans un instant.';
}
