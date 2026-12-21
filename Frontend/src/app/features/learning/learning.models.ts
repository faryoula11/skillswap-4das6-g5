// Contrats de learning-service (dates : Instant Java, en UTC).

export type QuizStatus = 'DRAFT' | 'PUBLISHED' | 'ARCHIVED';
export type ProgressStatus = 'IN_PROGRESS' | 'VALIDATED';
export type CertificateStatus = 'VALID' | 'REVOKED';

/** PageResponse ; `page` commence à 0. */
export interface LearningPageResponse<T> {
  readonly content: readonly T[];
  readonly page: number;
  readonly size: number;
  readonly totalElements: number;
  readonly totalPages: number;
}

/** QuizSummary */
export interface QuizSummary {
  readonly id: number;
  readonly skillId: number;
  readonly title: string;
  readonly status: QuizStatus;
  readonly passingScore: number;
  readonly questionCount: number;
}

/** QuizTakeResponse : vue de l'apprenant, sans les bonnes réponses. */
export interface QuizTake {
  readonly id: number;
  readonly skillId: number;
  readonly title: string;
  readonly description: string | null;
  readonly passingScore: number;
  readonly questions: readonly {
    readonly id: number;
    readonly content: string;
    readonly points: number;
    readonly options: readonly { readonly id: number; readonly label: string }[];
  }[];
}

/** QuestionResponse : vue du créateur, avec les bonnes réponses. */
export interface Question {
  readonly id: number;
  readonly content: string;
  readonly points: number;
  readonly options: readonly { readonly id: number; readonly label: string; readonly correct: boolean }[];
}

/** QuizResponse */
export interface Quiz {
  readonly id: number;
  readonly skillId: number;
  readonly title: string;
  readonly description: string | null;
  readonly passingScore: number;
  readonly status: QuizStatus;
  readonly questions: readonly Question[];
}

export interface QuizRequest {
  readonly skillId: number;
  readonly title: string;
  readonly description: string | null;
  readonly passingScore: number;
}
export interface QuestionRequest {
  readonly content: string;
  readonly points: number;
  readonly options: readonly { readonly label: string; readonly correct: boolean }[];
}

export interface AttemptRequest {
  /** Échange terminé à l'origine du test ; nécessaire pour demander ensuite un certificat. */
  readonly exchangeId: number | null;
  readonly answers: readonly { readonly questionId: number; readonly selectedOptionIds: readonly number[] }[];
}

/** AttemptResponse */
export interface AttemptResult {
  readonly attemptId: number;
  readonly quizId: number;
  readonly skillId: number;
  readonly score: number;
  readonly passed: boolean;
  readonly passingScore: number;
  readonly correctAnswers: number;
  readonly totalQuestions: number;
  readonly badge: Badge | null;
  readonly results: readonly { readonly questionId: number; readonly correct: boolean }[];
}

/** AttemptSummary */
export interface Attempt {
  readonly id: number;
  readonly quizId: number;
  readonly skillId: number;
  readonly score: number;
  readonly passed: boolean;
  readonly takenAt: string;
}

/** ProgressResponse */
export interface Progress {
  readonly skillId: number;
  readonly bestScore: number;
  readonly attemptsCount: number;
  readonly status: ProgressStatus;
  readonly validatedAt: string | null;
}

/** BadgeRequest */
export interface BadgeRequest {
  readonly code: string;
  readonly name: string;
  readonly description: string | null;
  readonly minScore: number;
}
/** BadgeResponse */
export interface Badge extends BadgeRequest {
  readonly id: number;
}
/** UserBadgeResponse */
export interface EarnedBadge {
  readonly id: number;
  readonly badge: Badge;
  readonly skillId: number;
  readonly awardedAt: string;
}

/** CertificateVerification : vue publique, sans le titulaire. */
export interface CertificateVerification {
  readonly code: string;
  readonly valid: boolean;
  readonly status: CertificateStatus;
  readonly skillId: number;
  readonly skillName: string | null;
  readonly score: number;
  readonly badgeCode: string | null;
  readonly issuedAt: string;
  readonly revokedAt: string | null;
}
/** CertificateResponse (champs utilisés ici) */
export interface Certificate {
  readonly id: number;
  readonly code: string;
  readonly skillId: number;
  readonly skillName: string | null;
  readonly attemptId: number;
  readonly exchangeId: number | null;
  readonly score: number;
  readonly badgeCode: string | null;
  readonly status: CertificateStatus;
  readonly issuedAt: string;
  readonly revokedAt: string | null;
  readonly revocationReason: string | null;
}

interface Label {
  readonly label: string;
  readonly badge: string;
}
export const QUIZ_STATUS: Record<QuizStatus, Label> = {
  DRAFT: { label: 'Brouillon', badge: 'badge-warning' },
  PUBLISHED: { label: 'Publié', badge: 'badge-success' },
  ARCHIVED: { label: 'Archivé', badge: '' },
};
export const PROGRESS_STATUS: Record<ProgressStatus, Label> = {
  IN_PROGRESS: { label: 'En cours', badge: 'badge-warning' },
  VALIDATED: { label: 'Validée', badge: 'badge-success' },
};
export const CERTIFICATE_STATUS: Record<CertificateStatus, Label> = {
  VALID: { label: 'Valide', badge: 'badge-success' },
  REVOKED: { label: 'Révoqué', badge: 'badge-danger' },
};

/** Un certificat peut se demander après une réussite, tant que la compétence n'en a pas déjà un valide. */
export function canRequestCertificate(attempt: Attempt, certificates: readonly Certificate[]): boolean {
  return attempt.passed && !certificates.some(({ skillId, status }) => skillId === attempt.skillId && status === 'VALID');
}

export const countLabel = (count: number, singular: string) => `${count} ${singular}${count > 1 ? 's' : ''}`;
