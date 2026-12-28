/** Données du forum (forum-service, via la Gateway : /api/forum/**). */

export type TopicStatus = 'OPEN' | 'CLOSED';
/** Pastilles du fil. */
export type TopicView = 'ALL' | 'UNANSWERED' | 'RESOLVED';
/** « Afficher » dans le menu Filtres. */
export type TopicAuthor = 'ANYONE' | 'ME' | 'ANSWERED_BY_ME';
export type TopicSort = 'RECENT' | 'ANSWERS';

export interface Answer {
  readonly id: number;
  readonly topicId: number;
  readonly authorId: string;
  readonly authorName: string | null;
  readonly content: string;
  readonly accepted: boolean;
  readonly score: number;
  /** L'auteur offre la compétence du sujet (information reçue de skill-service par RabbitMQ). */
  readonly expert: boolean;
  readonly createdAt: string;
  readonly updatedAt: string;
}

export interface Topic {
  readonly id: number;
  readonly title: string;
  readonly content: string;
  readonly authorId: string;
  readonly authorName: string | null;
  readonly skillId: number;
  readonly skillName: string | null;
  readonly exchangeId: number | null;
  readonly status: TopicStatus;
  readonly acceptedAnswerId: number | null;
  readonly answerCount: number;
  /** Aperçu de la meilleure réponse, affiché directement dans le fil. */
  readonly acceptedAnswer: Answer | null;
  readonly createdAt: string;
  readonly updatedAt: string;
}

export interface PageResponse<T> {
  readonly content: readonly T[];
  readonly page: number;
  readonly size: number;
  readonly totalElements: number;
  readonly totalPages: number;
}

export interface SkillStat {
  readonly skillId: number;
  readonly skillName: string | null;
  readonly topics: number;
  readonly open: number;
}

export interface ActiveExpert {
  readonly userId: string;
  readonly name: string | null;
  readonly answers: number;
  readonly acceptedAnswers: number;
  readonly skills: readonly string[];
}

/** Règles du forum lues dans le Config Server (GET /api/forum/rules). */
export interface ForumRules {
  readonly minAnswerLength: number;
}

export interface ForumStats {
  readonly totalTopics: number;
  readonly unansweredTopics: number;
  readonly resolvedTopics: number;
  readonly skills: readonly SkillStat[];
  readonly experts: readonly ActiveExpert[];
}

export interface TopicQuery {
  readonly view: TopicView;
  readonly author: TopicAuthor;
  readonly sort: TopicSort;
  readonly skillId: number | null;
  readonly q: string;
  readonly page: number;
}

export interface TopicRequest {
  readonly title: string;
  readonly content: string;
  readonly skillId: number;
  readonly exchangeId?: number | null;
}

/** Compétence du catalogue (skill-service), pour les listes déroulantes. */
export interface SkillOption {
  readonly id: number;
  readonly name: string;
}

/** Échange du membre (exchange-service), pour lier une question à une séance. */
export interface ExchangeOption {
  readonly id: number;
  readonly skillId: number;
  readonly status: string;
  readonly requesterKeycloakId: string;
  readonly receiverKeycloakId: string;
}

/** Signalement vu par un administrateur (GET /api/forum/admin/reports). */
export interface ForumReport {
  readonly id: number;
  readonly targetType: 'TOPIC' | 'ANSWER';
  readonly targetId: number;
  readonly reporterId: string;
  readonly reason: string;
  readonly status: 'PENDING' | 'RESOLVED' | 'REJECTED';
  readonly createdAt: string;
  readonly resolvedAt: string | null;
  /** Sujet à ouvrir pour voir le contenu (null si le contenu n'existe plus). */
  readonly topicId: number | null;
}

export type Loadable<T> =
  | { readonly state: 'loading' }
  | { readonly state: 'error'; readonly message: string }
  | { readonly state: 'ready'; readonly value: T };

export const DEFAULT_QUERY: TopicQuery = { view: 'ALL', author: 'ANYONE', sort: 'RECENT', skillId: null, q: '', page: 0 };

export const AUTHOR_LABELS: Record<TopicAuthor, string> = {
  ANYONE: 'Tout le monde',
  ME: 'Mes questions',
  ANSWERED_BY_ME: 'Mes réponses',
};

export const SORT_LABELS: Record<TopicSort, string> = {
  RECENT: 'Plus récents',
  ANSWERS: 'Plus de réponses',
};

/** Nom affiché : le nom enregistré par le forum, sinon un identifiant court. */
export function displayName(name: string | null | undefined, id: string): string {
  const clean = name?.trim();
  if (clean) return clean;
  return id === 'deleted-user' ? 'Membre supprimé' : 'Membre ' + id.slice(0, 6);
}

/** Initiales pour l'avatar : « Sarra Ben Ali » → « SA », « learner » → « LE ». */
export function initials(name: string): string {
  const words = name.trim().split(/\s+/).filter(Boolean);
  if (words.length === 0) return '?';
  if (words.length === 1) return [...words[0]].slice(0, 2).join('').toLocaleUpperCase('fr');
  return ([...words[0]][0] + [...words[words.length - 1]][0]).toLocaleUpperCase('fr');
}

export function skillLabel(topic: Pick<Topic, 'skillId' | 'skillName'>): string {
  return topic.skillName?.trim() || 'Compétence #' + topic.skillId;
}

/** Date relative : « à l'instant », « il y a 5 min », « il y a 2 h », « hier », « il y a 3 jours », puis la date. */
export function timeAgo(iso: string, now: Date = new Date()): string {
  const date = new Date(iso);
  const seconds = Math.max(0, (now.getTime() - date.getTime()) / 1000);
  if (seconds < 60) return "à l'instant";
  const minutes = Math.floor(seconds / 60);
  if (minutes < 60) return `il y a ${minutes} min`;
  const hours = Math.floor(minutes / 60);
  if (hours < 24) return `il y a ${hours} h`;
  const days = Math.floor(hours / 24);
  if (days === 1) return 'hier';
  if (days < 7) return `il y a ${days} jours`;
  return date.toLocaleDateString('fr-FR', { day: 'numeric', month: 'short', year: 'numeric' });
}

/** Couleur d'avatar stable pour un membre (mêmes couleurs que le design system). */
export function avatarTone(id: string): 'lavender' | 'lime' | 'peach' {
  let sum = 0;
  for (const char of id) sum += char.charCodeAt(0);
  return (['lavender', 'lime', 'peach'] as const)[sum % 3];
}
