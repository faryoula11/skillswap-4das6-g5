export type SkillType = 'OFFERED' | 'WANTED';
export type SkillLevel = 'BEGINNER' | 'INTERMEDIATE' | 'EXPERT';
export type MentorBadge = 'NOUVEAU' | 'CONFIRME' | 'MENTOR_VERIFIE' | 'TOP_MENTOR';
export type MarketStatus = 'PENURIE_CRITIQUE' | 'HAUTE_DEMANDE' | 'EQUILIBRE' | 'SATURE' | 'INACTIF';
export type OfferFreshnessStatus = 'FRESH' | 'AGING' | 'STALE';

export interface Category {
  readonly id: number;
  readonly name: string;
  readonly description: string | null;
  readonly skillsCount: number;
}

export interface CategoryRequest {
  readonly name: string;
  readonly description: string;
}

export interface Skill {
  readonly id: number;
  readonly name: string;
  readonly description: string | null;
  readonly categoryId: number;
  readonly categoryName: string;
  readonly averageRating?: number;
  readonly ratingCount?: number;
}

export interface SkillRequest {
  readonly name: string;
  readonly description: string;
  readonly categoryId: number;
}

export interface UserSkill {
  readonly id: number;
  readonly userId: string;
  readonly skillId: number;
  readonly skillName: string;
  readonly categoryName: string;
  readonly type: SkillType;
  readonly level: SkillLevel;
  readonly description: string | null;
  readonly active: boolean;
  readonly createdAt: string;
  readonly endorsementCount?: number;
  readonly mentorBadge?: MentorBadge;
  readonly endorsedByMe?: boolean;
}

export interface UserSkillRequest {
  readonly skillId: number;
  readonly type: SkillType;
  readonly level: SkillLevel;
  readonly description: string;
}

export interface PageResponse<T> {
  readonly content: readonly T[];
  readonly page: number;
  readonly size: number;
  readonly totalElements: number;
  readonly totalPages: number;
  readonly first: boolean;
  readonly last: boolean;
}

export interface SkillsStats {
  readonly totalCategories: number;
  readonly totalSkills: number;
  readonly totalUserSkills: number;
  readonly totalOffered: number;
  readonly totalWanted: number;
  readonly skillsByCategory: Readonly<Record<string, number>>;
}

export interface SkillMarketMetric {
  readonly skillId: number;
  readonly skillName: string;
  readonly categoryName: string;
  readonly offeredCount: number;
  readonly wantedCount: number;
  readonly expertMentorsCount: number;
  readonly tensionIndex: number;
  readonly pedagogicalRarityScore: number;
  readonly pedagogicalRarityLabel: string;
  readonly marketStatus: MarketStatus;
  readonly suggestedCreditMultiplier: number;
  readonly recommendation: string;
}

export interface SkillDuplicateCandidate {
  readonly sourceSkillId: number;
  readonly sourceSkillName: string;
  readonly targetSkillId: number;
  readonly targetSkillName: string;
  readonly similarityScore: number;
  readonly reason: string;
}

export interface SkillMergeResponse {
  readonly sourceSkillId: number;
  readonly sourceSkillName: string;
  readonly targetSkillId: number;
  readonly targetSkillName: string;
  readonly reassignedUserSkills: number;
  readonly mergedUserSkills: number;
  readonly migratedEndorsements: number;
  readonly targetSkill: Skill;
}

export interface SkillPrerequisiteRequest {
  readonly prerequisiteSkillId: number;
  readonly reason: string;
  readonly mandatory: boolean;
}

export interface SkillPathStep {
  readonly stepOrder: number;
  readonly skillId: number;
  readonly skillName: string;
  readonly categoryName: string;
  readonly reason: string | null;
  readonly mandatory: boolean;
  readonly alreadyMastered: boolean;
}

export interface SkillPathResponse {
  readonly skillId: number;
  readonly skillName: string;
  readonly categoryName: string;
  readonly totalPrerequisites: number;
  readonly masteredPrerequisites: number;
  readonly readinessPercent: number;
  readonly readinessMessage: string;
  readonly prerequisites: readonly SkillPathStep[];
  readonly nextSkills: readonly SkillPathStep[];
}

export interface StaleUserSkill {
  readonly userSkillId: number;
  readonly userId: string;
  readonly skillId: number;
  readonly skillName: string;
  readonly categoryName: string;
  readonly level: SkillLevel;
  readonly lastUpdatedAt: string;
  readonly daysSinceUpdate: number;
  readonly endorsementCount: number;
  readonly freshnessStatus: OfferFreshnessStatus;
  readonly freshnessLabel: string;
  readonly suggestedAction: string;
}

export interface StaleSkillsReport {
  readonly thresholdDays: number;
  readonly totalActiveOffered: number;
  readonly staleCount: number;
  readonly agingCount: number;
  readonly freshCount: number;
  readonly offers: readonly StaleUserSkill[];
}

export interface MarketRadarResponse {
  readonly totalSkillsAnalyzed: number;
  readonly criticalShortagesCount: number;
  readonly highDemandCount: number;
  readonly balancedCount: number;
  readonly saturatedCount: number;
  readonly skills: readonly SkillMarketMetric[];
}

export interface SwapHop {
  readonly fromUserId: string;
  readonly toUserId: string;
  readonly mentorUserSkillId: number;
  readonly skillId: number;
  readonly skillName: string;
  readonly categoryName: string;
  readonly mentorLevel: SkillLevel;
  readonly learnerTargetLevel: SkillLevel;
  readonly mentorBadge: MentorBadge;
}

export interface SwapCircle {
  readonly circleType: 'DIRECT_2_WAY' | 'TRIANGULAR_3_WAY';
  readonly compatibilityScore: number;
  readonly summary: string;
  readonly hops: readonly SwapHop[];
}

export interface SwapMatchingResponse {
  readonly userId: string;
  readonly directMatchesCount: number;
  readonly triangularCirclesCount: number;
  readonly directMatches: readonly SwapCircle[];
  readonly triangularCircles: readonly SwapCircle[];
}

export interface SwapSimulationResponse {
  readonly skillId: number;
  readonly skillName: string;
  readonly categoryName: string;
  readonly simulatedType: SkillType;
  readonly simulatedLevel: SkillLevel;
  readonly alreadyDeclared: boolean;
  readonly oppositeTypeConflict: boolean;
  readonly message: string;
  readonly currentTotalCircles: number;
  readonly simulatedTotalCircles: number;
  readonly newlyUnlockedCount: number;
  readonly bestNewCompatibilityScore: number;
  readonly newlyUnlockedDirectMatches: readonly SwapCircle[];
  readonly newlyUnlockedTriangularCircles: readonly SwapCircle[];
}

export interface EndorsementItem {
  readonly id: number;
  readonly endorserUserId: string;
  readonly comment: string | null;
  readonly createdAt: string;
}

export interface EndorsementSummary {
  readonly userSkillId: number;
  readonly mentorUserId: string;
  readonly skillName: string;
  readonly endorsementCount: number;
  readonly mentorBadge: MentorBadge;
  readonly mentorBadgeLabel: string;
  readonly endorsedByMe: boolean;
  readonly endorsements: readonly EndorsementItem[];
}

export interface TopMentor {
  readonly userSkillId: number;
  readonly mentorUserId: string;
  readonly skillId: number;
  readonly skillName: string;
  readonly categoryName: string;
  readonly level: SkillLevel;
  readonly endorsementCount: number;
  readonly mentorBadge: MentorBadge;
  readonly mentorBadgeLabel: string;
  readonly endorsedByMe?: boolean;
}

export type Loadable<T> =
  | { readonly state: 'loading' }
  | { readonly state: 'ready'; readonly value: T }
  | { readonly state: 'error'; readonly message: string };

export const SKILL_LEVEL_LABELS: Record<SkillLevel, string> = {
  BEGINNER: 'Débutant',
  INTERMEDIATE: 'Intermédiaire',
  EXPERT: 'Expert',
};

export const SKILL_TYPE_LABELS: Record<SkillType, string> = {
  OFFERED: 'Proposée',
  WANTED: 'Recherchée',
};

export const MENTOR_BADGE_META: Record<MentorBadge, { readonly label: string; readonly tone: string }> = {
  NOUVEAU: { label: 'Nouveau mentor', tone: '' },
  CONFIRME: { label: 'Mentor confirmé', tone: 'badge-info' },
  MENTOR_VERIFIE: { label: 'Mentor vérifié', tone: 'badge-success' },
  TOP_MENTOR: { label: 'Top Mentor ★', tone: 'badge-warning' },
};

export const MARKET_STATUS_META: Record<MarketStatus, { readonly label: string; readonly tone: string }> = {
  PENURIE_CRITIQUE: { label: 'Très recherchée', tone: 'badge-danger' },
  HAUTE_DEMANDE: { label: 'Recherchée', tone: 'badge-warning' },
  EQUILIBRE: { label: 'Équilibré', tone: 'badge-success' },
  SATURE: { label: 'Beaucoup de mentors', tone: 'badge-info' },
  INACTIF: { label: 'Aucune déclaration', tone: '' },
};

export const FRESHNESS_META: Record<OfferFreshnessStatus, { readonly label: string; readonly tone: string }> = {
  FRESH: { label: 'À jour', tone: 'badge-success' },
  AGING: { label: 'Bientôt à vérifier', tone: 'badge-info' },
  STALE: { label: 'À actualiser', tone: 'badge-warning' },
};

export function shortMemberId(userId: string, currentUserId?: string): string {
  if (currentUserId && userId === currentUserId) return 'Toi';
  if (userId.length <= 16) return userId;
  return `${userId.slice(0, 8)}…${userId.slice(-4)}`;
}
