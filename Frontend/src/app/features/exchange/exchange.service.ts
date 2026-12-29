import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { Exchange, ExchangeAction, ExchangeStatistics, HistoryQuery, PageResponse, PartnerName, SessionAction, SessionSlot, Skill, SkillOffer, SpringPage, TrainingSession } from './exchange.models';

/** Nombre d'offres par page. */
const OFFERS_PAGE_SIZE = 10;
const HISTORY_PAGE_SIZE = 10;

/** Appels de la page Mes échanges ; le JWT est ajouté par authInterceptor. */
@Injectable({ providedIn: 'root' })
export class ExchangeService {
  private readonly http = inject(HttpClient);

  getMine(): Observable<Exchange[]> {
    return this.http.get<Exchange[]>('/api/exchanges/my');
  }
  /** Noms connus des partenaires de l'utilisateur, en un seul appel. */
  getPartners(): Observable<PartnerName[]> {
    return this.http.get<PartnerName[]>('/api/exchanges/partners');
  }
  getMyStatistics(): Observable<ExchangeStatistics> {
    return this.http.get<ExchangeStatistics>('/api/exchanges/statistics/my');
  }
  /** Échanges de l'utilisateur, du plus récent au plus ancien ; seuls les filtres remplis sont envoyés. */
  removeFromHistory(id: number): Observable<void> {
    return this.http.delete<void>(`/api/exchanges/${id}`);
  }

  getHistory({ page, ...filters }: HistoryQuery): Observable<SpringPage<Exchange>> {
    const active = Object.fromEntries(Object.entries(filters).filter(([, value]) => value));
    return this.http.get<SpringPage<Exchange>>('/api/exchanges/history', { params: { ...active, page, size: HISTORY_PAGE_SIZE } });
  }
  getById(id: number): Observable<Exchange> {
    return this.http.get<Exchange>(`/api/exchanges/${id}`);
  }
  getSessions(exchangeId: number): Observable<TrainingSession[]> {
    return this.http.get<TrainingSession[]>(`/api/training-sessions/exchange/${exchangeId}`);
  }
  getSkill(id: number): Observable<Skill> {
    return this.http.get<Skill>(`/api/skills/${id}`);
  }
  /** Offres actives de tous les membres, y compris celles de l'utilisateur connecté. */
  getOffers(page: number): Observable<PageResponse<SkillOffer>> {
    return this.http.get<PageResponse<SkillOffer>>('/api/user-skills', {
      params: { type: 'OFFERED', page, size: OFFERS_PAGE_SIZE },
    });
  }
  /**
   * Offre d'un formateur pour une compétence, telle que skill-service la connaît maintenant ;
   * l'offre active en priorité, sinon l'offre inactive, sinon `null`.
   */
  findOffer(teacherId: string, skillId: number): Observable<SkillOffer | null> {
    return this.http.get<PageResponse<SkillOffer>>('/api/user-skills', {
      params: { userId: teacherId, skillId, type: 'OFFERED', page: 0, size: OFFERS_PAGE_SIZE },
    }).pipe(map(({ content }) => {
      const matching = content.filter(offer => offer.userId === teacherId && offer.skillId === skillId && offer.type === 'OFFERED');
      return matching.find(offer => offer.active) ?? matching[0] ?? null;
    }));
  }
  createExchange(offer: SkillOffer): Observable<Exchange> {
    return this.http.post<Exchange>('/api/exchanges', { receiverKeycloakId: offer.userId, skillId: offer.skillId });
  }
  /** Réservation et remboursement des crédits sont gérés par le backend. */
  execute(action: ExchangeAction, id: number): Observable<Exchange> {
    return this.http.patch<Exchange>(`/api/exchanges/${id}/${action}`, null);
  }
  scheduleSession(exchangeId: number, slot: SessionSlot): Observable<TrainingSession> {
    return this.http.post<TrainingSession>('/api/training-sessions', { exchangeId, ...slot });
  }
  rescheduleSession(id: number, slot: SessionSlot): Observable<TrainingSession> {
    return this.http.patch<TrainingSession>(`/api/training-sessions/${id}/reschedule`, slot);
  }
  createMeetingLink(id: number): Observable<TrainingSession> {
    return this.http.post<TrainingSession>(`/api/training-sessions/${id}/meeting-link`, null);
  }
  /** La seconde confirmation termine aussi l'échange, côté backend. */
  advanceSession(action: SessionAction, id: number): Observable<TrainingSession> {
    return this.http.patch<TrainingSession>(`/api/training-sessions/${id}/${action}`, null);
  }
}

/** La séance a commencé entre l'affichage du bouton et la confirmation. */
export class SessionStartedError extends Error {}

export interface ActionFailure {
  readonly message: string;
  /** Vrai si l'affichage ne correspond peut-être plus à l'état réel de l'échange. */
  readonly outdated: boolean;
}

/** Raison métier d'exchange-service (`{ error }`), sans confondre avec l'erreur générique de Spring (`{ status, error… }`). */
function backendReason(error: unknown): string | null {
  const body: unknown = error instanceof HttpErrorResponse ? error.error : null;
  if (typeof body !== 'object' || body === null || 'status' in body || !('error' in body)) return null;
  return typeof body.error === 'string' && body.error ? body.error : null;
}

export function sessionFailure(error: unknown): ActionFailure {
  const status = error instanceof HttpErrorResponse ? error.status : undefined;
  const reason = backendReason(error);
  if (status === 400) return { message: reason ? `${reason}.` : 'Vérifie la date, l’heure et la durée.', outdated: false };
  // Conflit horaire, séance déjà créée ou commencée, lien déjà généré : le backend précise lequel.
  if (status === 409 && reason) return { message: `${reason}.`, outdated: true };
  return actionFailure(error);
}

/** Échec de création ; `outdated` si la demande a peut-être été créée malgré l'erreur. */
export function requestFailure(error: unknown): ActionFailure {
  const reason = backendReason(error);
  switch (error instanceof HttpErrorResponse ? error.status : undefined) {
    case 400:
      return { message: reason ? `${reason}.` : "Cette offre ne peut pas être demandée.", outdated: false };
    case 401:
      return { message: errorMessage(error), outdated: false };
    case 403:
      return { message: "Tu n'es pas autorisé à envoyer cette demande.", outdated: false };
    case 409:
      return { message: reason ? `${reason}.` : 'Cette demande existe peut-être déjà. Vérifie tes demandes.', outdated: true };
    case 503:
      return { message: "Le service est temporairement indisponible : ta demande n'a pas été envoyée. Réessaie dans un instant.", outdated: false };
    default:
      return { message: "L'envoi n'a pas pu être confirmé. Vérifie tes demandes avant de réessayer.", outdated: true };
  }
}

export function actionFailure(error: unknown): ActionFailure {
  if (error instanceof SessionStartedError) {
    return { message: "Une séance a déjà commencé : cet échange ne peut plus être annulé.", outdated: true };
  }
  switch (error instanceof HttpErrorResponse ? error.status : undefined) {
    case 401:
      return { message: errorMessage(error), outdated: false };
    case 402:
      return { message: "L'apprenant n'a pas assez de crédits pour cet échange. La demande reste en attente.", outdated: false };
    case 403:
      return { message: "Tu n'es pas autorisé à effectuer cette action.", outdated: true };
    case 404:
      return { message: "Cet échange n'existe plus.", outdated: true };
    case 409: {
      // Statut déjà changé, mais aussi portefeuille absent ou inactif : seul le backend connaît la raison.
      const reason = backendReason(error);
      return {
        message: reason
          ? `Action impossible : ${reason}.`
          : "Action impossible : le statut de cet échange ne le permet plus.",
        outdated: true,
      };
    }
    case 503:
      return { message: 'Le service est temporairement indisponible. Réessaie dans un instant.', outdated: false };
    default:
      return { message: "L'action n'a pas pu être confirmée. Vérifie le statut de l'échange avant de réessayer.", outdated: true };
  }
}

export function errorMessage(error: unknown): string {
  switch (error instanceof HttpErrorResponse ? error.status : undefined) {
    case 401:
      return 'Ta session a expiré. Reconnecte-toi pour continuer.';
    case 403:
      return "Tu n'as pas accès à ces informations.";
    case 404:
      return 'Ces informations sont introuvables.';
    default:
      return 'Le service est indisponible pour le moment. Réessaie dans un instant.';
  }
}
