import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  Category,
  CategoryRequest,
  EndorsementSummary,
  MarketRadarResponse,
  MarketStatus,
  PageResponse,
  Skill,
  SkillDuplicateCandidate,
  SkillLevel,
  SkillMergeResponse,
  SkillPathResponse,
  SkillPrerequisiteRequest,
  SkillRequest,
  SkillsStats,
  SkillType,
  StaleSkillsReport,
  SwapMatchingResponse,
  SwapSimulationResponse,
  TopMentor,
  UserSkill,
  UserSkillRequest,
} from './skills.models';

/** Appels REST vers skill-service via le proxy Angular (/api/** -> Gateway :8090). */
@Injectable({ providedIn: 'root' })
export class SkillsService {
  private readonly http = inject(HttpClient);

  // --- Catégories ---
  getCategories(): Observable<Category[]> {
    return this.http.get<Category[]>('/api/categories');
  }

  createCategory(request: CategoryRequest): Observable<Category> {
    return this.http.post<Category>('/api/categories', request);
  }

  deleteCategory(id: number): Observable<void> {
    return this.http.delete<void>(`/api/categories/${id}`);
  }

  // --- Catalogue des compétences ---
  searchSkills(params: { categoryId?: number | null; q?: string; page?: number; size?: number }): Observable<PageResponse<Skill>> {
    const query: Record<string, string | number> = {
      page: params.page ?? 0,
      size: params.size ?? 9,
    };
    if (params.categoryId) query['categoryId'] = params.categoryId;
    if (params.q && params.q.trim()) query['q'] = params.q.trim();
    return this.http.get<PageResponse<Skill>>('/api/skills', { params: query });
  }

  createSkill(request: SkillRequest): Observable<Skill> {
    return this.http.post<Skill>('/api/skills', request);
  }

  updateSkill(id: number, request: SkillRequest): Observable<Skill> {
    return this.http.put<Skill>(`/api/skills/${id}`, request);
  }

  deleteSkill(id: number): Observable<void> {
    return this.http.delete<void>(`/api/skills/${id}`);
  }

  getStats(): Observable<SkillsStats> {
    return this.http.get<SkillsStats>('/api/skills/stats');
  }

  // --- Maintenance catalogue ADMIN : Détection & Fusion de doublons ---
  detectDuplicates(): Observable<SkillDuplicateCandidate[]> {
    return this.http.get<SkillDuplicateCandidate[]>('/api/skills/duplicates');
  }

  mergeSkills(sourceSkillId: number, targetSkillId: number): Observable<SkillMergeResponse> {
    return this.http.post<SkillMergeResponse>('/api/skills/merge', { sourceSkillId, targetSkillId });
  }

  // --- Parcours de prérequis (SkillPath) ---
  getSkillPath(skillId: number): Observable<SkillPathResponse> {
    return this.http.get<SkillPathResponse>(`/api/skills/${skillId}/path`);
  }

  addPrerequisite(skillId: number, request: SkillPrerequisiteRequest): Observable<SkillPathResponse> {
    return this.http.post<SkillPathResponse>(`/api/skills/${skillId}/prerequisites`, request);
  }

  removePrerequisite(skillId: number, prerequisiteSkillId: number): Observable<void> {
    return this.http.delete<void>(`/api/skills/${skillId}/prerequisites/${prerequisiteSkillId}`);
  }

  // --- Détection des offres inactives / fraîcheur ---
  getMyStaleOffers(days = 90): Observable<StaleSkillsReport> {
    return this.http.get<StaleSkillsReport>('/api/user-skills/me/stale', { params: { days } });
  }

  refreshUserSkill(userSkillId: number): Observable<UserSkill> {
    return this.http.patch<UserSkill>(`/api/user-skills/${userSkillId}/refresh`, {});
  }

  getGlobalStaleOffers(days = 90): Observable<StaleSkillsReport> {
    return this.http.get<StaleSkillsReport>('/api/skills/stale-offers', { params: { days } });
  }

  // --- Fonctionnalité avancée : Market Radar ---
  getMarketRadar(params?: { categoryId?: number | null; status?: MarketStatus | null }): Observable<MarketRadarResponse> {
    const query: Record<string, string | number> = {};
    if (params?.categoryId) query['categoryId'] = params.categoryId;
    if (params?.status) query['status'] = params.status;
    return this.http.get<MarketRadarResponse>('/api/skills/market-radar', { params: query });
  }

  // --- Compétences déclarées par les membres ---
  getMySkills(): Observable<UserSkill[]> {
    return this.http.get<UserSkill[]>('/api/user-skills/me');
  }

  searchUserSkills(params: { userId?: string; skillId?: number; type?: SkillType; page?: number; size?: number }): Observable<PageResponse<UserSkill>> {
    const query: Record<string, string | number> = {
      page: params.page ?? 0,
      size: params.size ?? 12,
    };
    if (params.userId) query['userId'] = params.userId;
    if (params.skillId) query['skillId'] = params.skillId;
    if (params.type) query['type'] = params.type;
    return this.http.get<PageResponse<UserSkill>>('/api/user-skills', { params: query });
  }

  declareSkill(request: UserSkillRequest): Observable<UserSkill> {
    return this.http.post<UserSkill>('/api/user-skills', request);
  }

  updateUserSkill(id: number, request: UserSkillRequest): Observable<UserSkill> {
    return this.http.put<UserSkill>(`/api/user-skills/${id}`, request);
  }

  deleteUserSkill(id: number): Observable<void> {
    return this.http.delete<void>(`/api/user-skills/${id}`);
  }

  // --- Fonctionnalité avancée : Cercles d'échange 2-Way & 3-Way ---
  getMySwapCircles(maxCircles = 10): Observable<SwapMatchingResponse> {
    return this.http.get<SwapMatchingResponse>('/api/user-skills/swap-circles', {
      params: { maxCircles },
    });
  }

  // --- Fonctionnalité avancée : Simulateur "Et si..." (What-If) en lecture seule ---
  simulateSwapCircles(
    skillId: number,
    type: SkillType,
    level: SkillLevel = 'INTERMEDIATE',
    maxCircles = 10,
  ): Observable<SwapSimulationResponse> {
    return this.http.get<SwapSimulationResponse>('/api/user-skills/swap-circles/simulate', {
      params: { skillId, type, level, maxCircles },
    });
  }

  // --- Fonctionnalité avancée : Endorsements & Top Mentors ---
  endorseUserSkill(userSkillId: number, comment?: string): Observable<EndorsementSummary> {
    return this.http.post<EndorsementSummary>(`/api/user-skills/${userSkillId}/endorse`, comment ? { comment } : {});
  }

  removeEndorsement(userSkillId: number): Observable<void> {
    return this.http.delete<void>(`/api/user-skills/${userSkillId}/endorse`);
  }

  getEndorsements(userSkillId: number): Observable<EndorsementSummary> {
    return this.http.get<EndorsementSummary>(`/api/user-skills/${userSkillId}/endorsements`);
  }

  getTopMentors(skillId?: number | null, limit = 12): Observable<TopMentor[]> {
    const params: Record<string, number> = { limit };
    if (skillId) params['skillId'] = skillId;
    return this.http.get<TopMentor[]>('/api/user-skills/top-mentors', { params });
  }
}

/** Extrait un message clair depuis une réponse Problem Details (RFC 7807) ou une erreur HTTP. */
export function extractApiError(error: unknown, fallback = 'Le service des compétences est indisponible pour le moment.'): string {
  if (error instanceof HttpErrorResponse) {
    const body = error.error as { detail?: unknown; message?: unknown; title?: unknown } | null;
    if (body && typeof body === 'object') {
      if (typeof body.detail === 'string' && body.detail.trim()) return body.detail;
      if (typeof body.message === 'string' && body.message.trim()) return body.message;
      if (typeof body.title === 'string' && body.title.trim()) return body.title;
    }
    if (error.status === 401) return 'Connecte-toi pour continuer.';
    if (error.status === 403) return "Tu n'as pas les droits nécessaires pour cette opération.";
    if (error.status === 404) return 'Cette ressource est introuvable.';
    if (error.status === 409) return 'Cette donnée existe déjà ou est encore utilisée.';
  }
  return fallback;
}
