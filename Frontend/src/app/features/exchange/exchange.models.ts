// Contrats d'exchange-service et de skill-service (dates : LocalDateTime Java, sans fuseau).

export type ExchangeStatus = 'PENDING' | 'ACCEPTED' | 'REJECTED' | 'CANCELLED' | 'COMPLETED';
export type SessionStatus = 'SCHEDULED' | 'IN_PROGRESS' | 'AWAITING_CONFIRMATION' | 'COMPLETED' | 'CANCELLED';

/** ExchangeResponse : le demandeur est l'apprenant, le destinataire est le formateur. */
export interface Exchange {
  readonly id: number;
  readonly skillId: number;
  readonly status: ExchangeStatus;
  readonly createdAt: string | null;
  readonly completedAt: string | null;
  readonly requesterKeycloakId: string | null;
  readonly receiverKeycloakId: string | null;
}

/** ExchangeStatisticsResponse */
export interface ExchangeStatistics {
  readonly totalExchanges: number;
  readonly pending: number;
  readonly accepted: number;
  readonly rejected: number;
  readonly cancelled: number;
  readonly completed: number;
  readonly completionRate: number;
}

/** TrainingSessionResponse */
export interface TrainingSession {
  readonly id: number;
  readonly exchangeId: number;
  readonly scheduledAt: string;
  readonly durationMinutes: number;
  readonly meetingLink: string | null;
  readonly status: SessionStatus;
  readonly requesterConfirmed: boolean;
  readonly receiverConfirmed: boolean;
  readonly completedAt: string | null;
}

/** Créneau de ScheduleSessionRequest ; `scheduledAt` est une heure locale, sans fuseau. */
export interface SessionSlot {
  readonly scheduledAt: string;
  readonly durationMinutes: number;
}

/** SkillResponse (champs utilisés ici) */
export interface Skill {
  readonly id: number;
  readonly name: string;
  readonly description: string | null;
  readonly categoryName: string | null;
}

/** Page d'exchange-service (format Spring VIA_DTO, différent de PageResponse) ; `number` commence à 0. */
export interface SpringPage<T> {
  readonly content: readonly T[];
  readonly page: {
    readonly number: number;
    readonly size: number;
    readonly totalElements: number;
    readonly totalPages: number;
  };
}

/** Filtres de l'historique ; une chaîne vide signifie « sans filtre ». Dates de création au format yyyy-MM-dd. */
export interface HistoryFilters {
  readonly status: ExchangeStatus | '';
  readonly startDate: string;
  readonly endDate: string;
}
export interface HistoryQuery extends HistoryFilters {
  readonly page: number;
}

/** Nom de la compétence, ou son numéro tant que le nom est inconnu. */
export function skillLabel(skills: ReadonlyMap<number, Skill>, id: number): string {
  return skills.get(id)?.name ?? `Compétence n° ${id}`;
}

export type SkillLevel = 'BEGINNER' | 'INTERMEDIATE' | 'EXPERT';

/** UserSkillResponse (champs utilisés ici) : `id` désigne la déclaration, `skillId` la compétence. */
export interface SkillOffer {
  readonly id: number;
  readonly userId: string;
  readonly skillId: number;
  readonly skillName: string;
  readonly categoryName: string | null;
  readonly type: 'OFFERED' | 'WANTED';
  readonly level: SkillLevel;
  readonly description: string | null;
  readonly active: boolean;
}

/** PageResponse de skill-service ; `page` commence à 0. */
export interface PageResponse<T> {
  readonly content: readonly T[];
  readonly page: number;
  readonly size: number;
  readonly totalElements: number;
  readonly totalPages: number;
  readonly last: boolean;
}

export const SKILL_LEVEL: Record<SkillLevel, string> = {
  BEGINNER: 'débutant',
  INTERMEDIATE: 'intermédiaire',
  EXPERT: 'expert',
};

/** Une offre se demande si elle est active et proposée par un autre membre. */
export function isRequestable(offer: SkillOffer, userId: string | undefined): boolean {
  return !!userId && offer.userId !== userId && offer.active && offer.type === 'OFFERED';
}

export type Direction = 'received' | 'sent';
export type ExchangeAction = 'accept' | 'reject' | 'cancel';
export type SessionAction = 'start' | 'finish' | 'confirm';

export type Loadable<T> =
  | { readonly state: 'loading' }
  | { readonly state: 'error'; readonly message: string }
  | { readonly state: 'ready'; readonly value: T };

export const EXCHANGE_STATUS: Record<ExchangeStatus, { readonly label: string; readonly badge: string }> = {
  PENDING: { label: 'En attente', badge: 'badge-warning' },
  ACCEPTED: { label: 'Accepté', badge: 'badge-success' },
  COMPLETED: { label: 'Terminé', badge: 'badge-info' },
  REJECTED: { label: 'Refusé', badge: 'badge-danger' },
  CANCELLED: { label: 'Annulé', badge: '' },
};

export const SESSION_STATUS: Record<SessionStatus, { readonly label: string; readonly badge: string }> = {
  SCHEDULED: { label: 'Programmée', badge: 'badge-success' },
  IN_PROGRESS: { label: 'En cours', badge: 'badge-success' },
  AWAITING_CONFIRMATION: { label: 'En attente de confirmation', badge: 'badge-warning' },
  COMPLETED: { label: 'Terminée', badge: 'badge-info' },
  CANCELLED: { label: 'Annulée', badge: '' },
};

export function directionOf(exchange: Exchange, userId: string | undefined): Direction | null {
  if (!userId) return null;
  if (exchange.receiverKeycloakId === userId) return 'received';
  if (exchange.requesterKeycloakId === userId) return 'sent';
  return null;
}

export function hasConfirmed(session: TrainingSession, direction: Direction): boolean {
  return direction === 'sent' ? session.requesterConfirmed : session.receiverConfirmed;
}

/** Étape suivante possible pour l'utilisateur, selon les règles du backend. */
export function nextSessionAction(session: TrainingSession, direction: Direction | null, now: Date): SessionAction | null {
  if (!direction) return null;
  switch (session.status) {
    case 'SCHEDULED':
      return session.meetingLink && new Date(session.scheduledAt) <= now ? 'start' : null;
    case 'IN_PROGRESS':
      return 'finish';
    case 'AWAITING_CONFIRMATION':
      return hasConfirmed(session, direction) ? null : 'confirm';
    default:
      return null;
  }
}

/** Séance programmée à venir la plus proche, ou `null`. */
export function nextSession(sessions: readonly TrainingSession[], now = new Date()): TrainingSession | null {
  return sessions
    .filter(session => session.status === 'SCHEDULED' && new Date(session.scheduledAt) > now)
    .reduce<TrainingSession | null>(
      (next, session) => (!next || new Date(session.scheduledAt) < new Date(next.scheduledAt) ? session : next),
      null,
    );
}

const DATE = new Intl.DateTimeFormat('fr-FR', { dateStyle: 'long' });
const DATE_TIME = new Intl.DateTimeFormat('fr-FR', { dateStyle: 'full', timeStyle: 'short' });

const MONTH = new Intl.DateTimeFormat('fr-FR', { month: 'short' });
const WEEKDAY = new Intl.DateTimeFormat('fr-FR', { weekday: 'long' });

/** Éléments de la vignette calendrier. */
export function calendarParts(value: string): { month: string; day: number; weekday: string } {
  const date = new Date(value);
  return { month: MONTH.format(date), day: date.getDate(), weekday: WEEKDAY.format(date) };
}

const MONTH_YEAR = new Intl.DateTimeFormat('fr-FR', { month: 'long', year: 'numeric' });
const WEEKDAY_INITIAL = new Intl.DateTimeFormat('fr-FR', { weekday: 'narrow' });

/** Semaine (du lundi au dimanche) contenant la date, en heure locale. */
export function weekOf(value: string): { month: string; days: { weekday: string; day: number; selected: boolean }[] } {
  const date = new Date(value);
  const monday = date.getDate() - ((date.getDay() + 6) % 7);
  const days = Array.from({ length: 7 }, (_, index) => {
    const day = new Date(date.getFullYear(), date.getMonth(), monday + index);
    return { weekday: WEEKDAY_INITIAL.format(day), day: day.getDate(), selected: day.getDay() === date.getDay() };
  });
  return { month: MONTH_YEAR.format(date), days };
}

export const formatDate = (value: string) => DATE.format(new Date(value));
export const formatDateTime = (value: string) => DATE_TIME.format(new Date(value));

export function formatDuration(minutes: number): string {
  const hours = Math.floor(minutes / 60);
  const rest = minutes % 60;
  if (!hours) return `${rest} min`;
  return rest ? `${hours} h ${String(rest).padStart(2, '0')}` : `${hours} h`;
}
