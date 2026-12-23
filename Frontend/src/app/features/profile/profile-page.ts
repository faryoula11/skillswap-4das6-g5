import { HttpClient } from '@angular/common/http';
import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { catchError, forkJoin, of } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { MENTOR_BADGE_META, MentorBadge, SwapMatchingResponse, UserSkill } from '../skills/skills.models';

interface CreditWalletSummary {
  readonly balance?: number;
  readonly totalEarned?: number;
  readonly totalSpent?: number;
}

interface ExchangeStatsSummary {
  readonly totalExchanges?: number;
  readonly completed?: number;
  readonly completionRate?: number;
}

export interface ProfileOverview {
  readonly offeredCount: number | null;
  readonly wantedCount: number | null;
  readonly topMentorBadge: MentorBadge | null;
  readonly circlesCount: number | null;
  readonly creditBalance: number | null;
  readonly totalEarned: number | null;
  readonly totalSpent: number | null;
  readonly totalExchanges: number | null;
  readonly completedExchanges: number | null;
  readonly completionRate: number | null;
  readonly learningBadgesCount: number | null;
  readonly averageRating: number | null;
}

interface RoleChip {
  readonly code: string;
  readonly label: string;
  readonly tone: string;
}

interface QuickLink {
  readonly title: string;
  readonly description: string;
  readonly path: string;
  readonly badge: string;
  readonly variant: string;
}

const IGNORED_KEYCLOAK_ROLES = new Set([
  'offline_access',
  'uma_authorization',
  'default-roles-skillswap',
]);

const ROLE_LABELS: Record<string, { readonly label: string; readonly tone: string }> = {
  ADMIN: { label: 'Administrateur', tone: 'badge-warning' },
  USER: { label: 'Membre SkillSwap', tone: 'badge-success' },
  CREDIT_ADMIN: { label: 'Admin Crédits', tone: 'badge-info' },
};

const BADGE_PRIORITY: Record<MentorBadge, number> = {
  NOUVEAU: 0,
  CONFIRME: 1,
  MENTOR_VERIFIE: 2,
  TOP_MENTOR: 3,
};

@Component({
  selector: 'app-profile-page',
  imports: [RouterLink],
  templateUrl: './profile-page.html',
  styleUrl: './profile-page.scss',
})
export class ProfilePage {
  private readonly auth = inject(AuthService);
  private readonly http = inject(HttpClient);
  private readonly destroyRef = inject(DestroyRef);

  readonly user = this.auth.user;
  readonly keycloakAccountUrl = 'http://localhost:8180/realms/skillswap/account';
  readonly copied = signal(false);
  readonly loadingOverview = signal(false);
  readonly badgeMeta = MENTOR_BADGE_META;

  readonly overview = signal<ProfileOverview>({
    offeredCount: null,
    wantedCount: null,
    topMentorBadge: null,
    circlesCount: null,
    creditBalance: null,
    totalEarned: null,
    totalSpent: null,
    totalExchanges: null,
    completedExchanges: null,
    completionRate: null,
    learningBadgesCount: null,
    averageRating: null,
  });

  readonly roleChips = computed<readonly RoleChip[]>(() => {
    const raw = this.user()?.roles ?? [];
    const seen = new Set<string>();
    const chips: RoleChip[] = [];

    for (const role of raw) {
      if (!role || IGNORED_KEYCLOAK_ROLES.has(role.toLowerCase())) continue;
      const key = role.toUpperCase();
      if (seen.has(key)) continue;
      seen.add(key);
      const meta = ROLE_LABELS[key];
      chips.push({
        code: role,
        label: meta?.label ?? role,
        tone: meta?.tone ?? '',
      });
    }
    return chips;
  });

  readonly isAdmin = computed(() => this.auth.hasRole('ADMIN') || this.auth.hasRole('admin'));

  readonly quickLinks: readonly QuickLink[] = [
    {
      title: 'Mes compétences & Cercles',
      description: 'Gère tes compétences offertes/recherchées et tes cercles d’échange 2-Way / 3-Way.',
      path: '/mes-competences',
      badge: 'MS2 · Skill',
      variant: 'card-lime',
    },
    {
      title: 'Mes échanges & Séances',
      description: 'Suis tes demandes en attente, séances planifiées et historique.',
      path: '/mes-echanges',
      badge: 'MS3 · Exchange',
      variant: 'card-lavender',
    },
    {
      title: 'Mon portefeuille',
      description: 'Consulte ton solde de crédits-temps (1h = 1 crédit) et tes mouvements.',
      path: '/portefeuille',
      badge: 'MS4 · Credit',
      variant: '',
    },
    {
      title: 'Apprentissage & Quiz',
      description: 'Passe tes quiz de validation et débloque tes badges & certificats PDF.',
      path: '/apprentissage',
      badge: 'Learning',
      variant: '',
    },
    {
      title: 'Forum communautaire',
      description: 'Pose tes questions techniques et aide les autres membres.',
      path: '/forum',
      badge: 'MS6 · Forum',
      variant: '',
    },
    {
      title: 'Pour toi (Neo4j)',
      description: 'Recommandations personnalisées de compétences et meilleurs enseignants.',
      path: '/recommandations',
      badge: 'MS7 · Neo4j',
      variant: '',
    },
  ];

  constructor() {
    this.loadOverview();
  }

  loadOverview(): void {
    const current = this.user();
    if (!current?.id) return;

    this.loadingOverview.set(true);

    forkJoin({
      mySkills: this.http.get<UserSkill[]>('/api/user-skills/me').pipe(catchError(() => of(null))),
      circles: this.http
        .get<SwapMatchingResponse>('/api/user-skills/swap-circles', { params: { maxCircles: 10 } })
        .pipe(catchError(() => of(null))),
      wallet: this.http.get<CreditWalletSummary>('/api/credits/me').pipe(catchError(() => of(null))),
      exchangeStats: this.http.get<ExchangeStatsSummary>('/api/exchanges/statistics/my').pipe(catchError(() => of(null))),
      learningBadges: this.http.get<unknown[]>('/api/badges/me').pipe(catchError(() => of(null))),
      avgRating: this.http
        .get<number>(`/api/reviews/user/${encodeURIComponent(current.id)}/average`)
        .pipe(catchError(() => of(null))),
    })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(res => {
        const offered = res.mySkills ? res.mySkills.filter(s => s.type === 'OFFERED') : null;
        const wanted = res.mySkills ? res.mySkills.filter(s => s.type === 'WANTED') : null;
        let bestBadge: MentorBadge | null = null;
        if (offered) {
          for (const item of offered) {
            if (!item.mentorBadge) continue;
            if (!bestBadge || BADGE_PRIORITY[item.mentorBadge] > BADGE_PRIORITY[bestBadge]) {
              bestBadge = item.mentorBadge;
            }
          }
        }

        this.overview.set({
          offeredCount: offered ? offered.length : null,
          wantedCount: wanted ? wanted.length : null,
          topMentorBadge: bestBadge,
          circlesCount: res.circles ? res.circles.directMatchesCount + res.circles.triangularCirclesCount : null,
          creditBalance: typeof res.wallet?.balance === 'number' ? res.wallet.balance : null,
          totalEarned: typeof res.wallet?.totalEarned === 'number' ? res.wallet.totalEarned : null,
          totalSpent: typeof res.wallet?.totalSpent === 'number' ? res.wallet.totalSpent : null,
          totalExchanges: typeof res.exchangeStats?.totalExchanges === 'number' ? res.exchangeStats.totalExchanges : null,
          completedExchanges: typeof res.exchangeStats?.completed === 'number' ? res.exchangeStats.completed : null,
          completionRate: typeof res.exchangeStats?.completionRate === 'number' ? res.exchangeStats.completionRate : null,
          learningBadgesCount: Array.isArray(res.learningBadges) ? res.learningBadges.length : null,
          averageRating: typeof res.avgRating === 'number' ? res.avgRating : null,
        });
        this.loadingOverview.set(false);
      });
  }

  async copyUserId(): Promise<void> {
    const id = this.user()?.id;
    if (!id) return;
    try {
      await navigator.clipboard?.writeText(id);
      this.copied.set(true);
      setTimeout(() => this.copied.set(false), 2200);
    } catch {
      this.copied.set(false);
    }
  }

  logout(): void {
    void this.auth.logout();
  }
}
