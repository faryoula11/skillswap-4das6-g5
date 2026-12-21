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

/** PartnerResponse : nom d'un partenaire, retenu par exchange-service depuis le JWT de ce membre. */
export interface PartnerName {
  readonly keycloakId: string;
  readonly firstName: string | null;
  readonly lastName: string | null;
}

/** Autre participant d'un échange. `role` est son rôle dans l'échange, sans lien avec les rôles Keycloak. */
export interface Partner {
  readonly role: 'Formateur' | 'Apprenant' | 'Partenaire';
  readonly name: string | null;
  readonly initials: string;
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

/**
 * Demande préparée par une autre page (« Pour toi ») : formateur et compétence à présélectionner dans le formulaire.
 * Transmise par l'état de navigation, jamais dans l'URL, pour ne pas exposer l'identifiant Keycloak.
 * Elle ne vaut pas validation : l'offre est revérifiée, puis le backend refait tous ses contrôles à l'envoi.
 */
export interface PreparedRequest {
  readonly teacherId: string;
  readonly skillId: number;
}

/** Clé de la demande préparée dans l'état de navigation. */
export const PREPARED_REQUEST = 'skillswapPreparedRequest';

/** État de navigation à passer à « Mes échanges » (`[state]` d'un routerLink). */
export function preparedRequestState(teacherId: string, skillId: number): Record<string, PreparedRequest> {
  return { [PREPARED_REQUEST]: { teacherId, skillId } };
}

/** Lit une demande préparée ; toute valeur mal formée est ignorée. */
export function preparedRequestFrom(value: unknown): PreparedRequest | null {
  if (typeof value !== 'object' || value === null) return null;
  const { teacherId, skillId } = value as Record<string, unknown>;
  return typeof teacherId === 'string' && teacherId.trim() !== '' && teacherId.length <= 64
    && typeof skillId === 'number' && Number.isSafeInteger(skillId) && skillId > 0
    ? { teacherId, skillId }
    : null;
}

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

export function partnerOf(exchange: Exchange, direction: Direction | null, names: ReadonlyMap<string, PartnerName>): Partner {
  if (!direction) return { role: 'Partenaire', name: null, initials: '' };
  const found = names.get((direction === 'sent' ? exchange.receiverKeycloakId : exchange.requesterKeycloakId) ?? '');
  const parts = [found?.firstName, found?.lastName].map(part => part?.trim() ?? '').filter(Boolean);
  return {
    role: direction === 'sent' ? 'Formateur' : 'Apprenant',
    name: parts.join(' ') || null,
    initials: parts.map(part => [...part][0]).join('').toLocaleUpperCase('fr'),
  };
}

export function hasConfirmed(session: TrainingSession, direction: Direction): boolean {
  return direction === 'sent' ? session.requesterConfirmed : session.receiverConfirmed;
}

/** Étape suivante possible pour l'utilisateur, selon les règles du backend. */
export function nextSessionAction(session: TrainingSession, direction: Direction | null, now: Date): SessionAction | null {
  if (!direction) return null;
  switch (session.status) {
    case 'SCHEDULED':
      return session.meetingLink && sessionStart(session) <= now.getTime() ? 'start' : null;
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
  const time = now.getTime();
  const earliest = (list: readonly TrainingSession[]) => list.reduce<TrainingSession | null>(
    (next, session) => (!next || sessionStart(session) < sessionStart(next) ? session : next), null);
  // Annulées, terminées, en attente de confirmation ou créneau dépassé (même IN_PROGRESS) : exclues.
  const open = sessions.filter(session =>
    (session.status === 'SCHEDULED' || session.status === 'IN_PROGRESS') && sessionEnd(session) > time);
  return earliest(open.filter(session => sessionStart(session) <= time)) ?? earliest(open);
}

/** Champs d'une date LocalDateTime (« 2027-01-06T14:30:00 »), lus comme UTC pour calculer sans changer de fuseau. */
export function wallClock(value: string): Date {
  const [year, month, day, hours = 0, minutes = 0, seconds = 0] = value.split(/\D/).map(Number);
  return new Date(Date.UTC(year, month - 1, day, hours, minutes, seconds));
}

/** Fuseau des LocalDateTime du backend. */
export const BACKEND_TIME_ZONE = 'Africa/Tunis';
const ZONE_PARTS = new Intl.DateTimeFormat('en-US', {
  timeZone: BACKEND_TIME_ZONE, hourCycle: 'h23', year: 'numeric', month: '2-digit', day: '2-digit',
  hour: '2-digit', minute: '2-digit', second: '2-digit',
});
function zoneOffset(instant: number): number {
  const part = Object.fromEntries(ZONE_PARTS.formatToParts(instant).map(({ type, value }) => [type, Number(value)]));
  return Date.UTC(part['year'], part['month'] - 1, part['day'], part['hour'], part['minute'], part['second'])
    - Math.floor(instant / 1000) * 1000;
}
/** Instant réel d'une heure du backend, quel que soit le fuseau du navigateur. */
export function backendInstant(value: string): number {
  const wall = wallClock(value).getTime();
  return wall - zoneOffset(wall - zoneOffset(wall));
}
/** Date du jour à l'heure du backend, au format yyyy-MM-dd. */
export function backendToday(now = new Date()): string {
  return new Date(now.getTime() + zoneOffset(now.getTime())).toISOString().slice(0, 10);
}
export const sessionStart = (session: TrainingSession) => backendInstant(session.scheduledAt);
export const sessionEnd = (session: TrainingSession) => sessionStart(session) + session.durationMinutes * 60_000;

export type Countdown =
  | { readonly phase: 'before'; readonly units: readonly { value: string; label: string }[]; readonly spoken: string }
  | { readonly phase: 'now' }
  | { readonly phase: 'none' };

const UNITS = [
  { seconds: 86_400, label: 'j', word: 'jour' },
  { seconds: 3_600, label: 'h', word: 'heure' },
  { seconds: 60, label: 'min', word: 'minute' },
  { seconds: 1, label: 's', word: 'seconde' },
];

/** Temps restant ; à zéro, « C'est l'heure » tant que la séance est programmée ou en cours et pas finie. */
export function countdown(session: TrainingSession, now: number): Countdown {
  const start = sessionStart(session);
  const open = session.status === 'SCHEDULED' || session.status === 'IN_PROGRESS';
  if (!open || Number.isNaN(start) || now >= sessionEnd(session)) return { phase: 'none' };
  let left = Math.ceil((start - now) / 1000);
  if (left <= 0) return { phase: 'now' };

  // Seules les unités utiles s'affichent : pas de « 0 j » à quelques heures de la séance.
  const first = UNITS.findIndex(unit => left >= unit.seconds);
  const values = UNITS.slice(first).map(unit => {
    const value = Math.floor(left / unit.seconds);
    left -= value * unit.seconds;
    return { unit, value };
  });
  return {
    phase: 'before',
    units: values.map(({ unit, value }, index) => ({ value: index ? String(value).padStart(2, '0') : String(value), label: unit.label })),
    spoken: values.filter(({ value }) => value).map(({ unit, value }) => `${value} ${unit.word}${value > 1 ? 's' : ''}`).join(' '),
  };
}

// Les dates « murales » de wallClock se lisent en UTC : l'heure affichée est celle du backend.
const DATE = new Intl.DateTimeFormat('fr-FR', { dateStyle: 'long', timeZone: 'UTC' });
const DATE_TIME = new Intl.DateTimeFormat('fr-FR', { dateStyle: 'full', timeStyle: 'short', timeZone: 'UTC' });

const MONTH = new Intl.DateTimeFormat('fr-FR', { month: 'short', timeZone: 'UTC' });
const WEEKDAY = new Intl.DateTimeFormat('fr-FR', { weekday: 'long', timeZone: 'UTC' });

/** Éléments de la vignette calendrier. */
export function calendarParts(value: string): { month: string; day: number; weekday: string } {
  const date = wallClock(value);
  return { month: MONTH.format(date), day: date.getUTCDate(), weekday: WEEKDAY.format(date) };
}

const MONTH_YEAR = new Intl.DateTimeFormat('fr-FR', { month: 'long', year: 'numeric', timeZone: 'UTC' });
const WEEKDAY_INITIAL = new Intl.DateTimeFormat('fr-FR', { weekday: 'narrow', timeZone: 'UTC' });

/** Semaine (du lundi au dimanche) contenant la date, à l'heure du backend. */
export function weekOf(value: string): { month: string; days: { weekday: string; day: number; selected: boolean }[] } {
  const date = wallClock(value);
  const monday = date.getUTCDate() - ((date.getUTCDay() + 6) % 7);
  const days = Array.from({ length: 7 }, (_, index) => {
    const day = new Date(Date.UTC(date.getUTCFullYear(), date.getUTCMonth(), monday + index));
    return { weekday: WEEKDAY_INITIAL.format(day), day: day.getUTCDate(), selected: day.getUTCDay() === date.getUTCDay() };
  });
  return { month: MONTH_YEAR.format(date), days };
}

export const formatDate = (value: string) => DATE.format(wallClock(value));
export const formatDateTime = (value: string) => DATE_TIME.format(wallClock(value));

export function formatDuration(minutes: number): string {
  const hours = Math.floor(minutes / 60);
  const rest = minutes % 60;
  if (!hours) return `${rest} min`;
  return rest ? `${hours} h ${String(rest).padStart(2, '0')}` : `${hours} h`;
}
