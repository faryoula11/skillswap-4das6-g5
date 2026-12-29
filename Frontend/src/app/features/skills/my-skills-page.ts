import { DOCUMENT } from '@angular/common';
import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import {
  FRESHNESS_META,
  Loadable,
  MENTOR_BADGE_META,
  SKILL_LEVEL_LABELS,
  SKILL_TYPE_LABELS,
  Skill,
  SkillLevel,
  SkillType,
  StaleSkillsReport,
  StaleUserSkill,
  SwapCircle,
  SwapMatchingResponse,
  SwapSimulationResponse,
  UserSkill,
} from './skills.models';
import { SkillsService, extractApiError } from './skills.service';
import { preparedRequestState } from '../exchange/exchange.models';

type MySkillsTab = 'profile' | 'circles';

import { MemberNames } from '../../core/members/member-names';

@Component({
  selector: 'app-my-skills-page',
  imports: [FormsModule, RouterLink],
  templateUrl: './my-skills-page.html',
  styleUrl: './my-skills-page.scss',
})
export class MySkillsPage {
  private readonly api = inject(SkillsService);
  private readonly auth = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly document = inject(DOCUMENT);

  readonly currentUserId = computed(() => this.auth.user()?.id ?? '');
  readonly activeTab = signal<MySkillsTab>('profile');
  readonly typeFilter = signal<SkillType | 'ALL'>('ALL');
  readonly notice = signal<{ readonly success: boolean; readonly message: string } | null>(null);

  // --- Données ---
  readonly mySkills = signal<Loadable<UserSkill[]>>({ state: 'loading' });
  readonly catalogSkills = signal<Skill[]>([]);
  readonly swapCircles = signal<Loadable<SwapMatchingResponse>>({ state: 'loading' });
  readonly staleReport = signal<StaleSkillsReport | null>(null);
  readonly staleThresholdDays = signal(90);
  readonly showAllFreshnessDetails = signal(false);
  readonly refreshingId = signal<number | null>(null);

  readonly freshnessByUserSkillId = computed(() => {
    const map = new Map<number, StaleUserSkill>();
    const report = this.staleReport();
    if (report) {
      for (const item of report.offers) {
        map.set(item.userSkillId, item);
      }
    }
    return map;
  });

  readonly staleOffersOnly = computed(() => {
    const report = this.staleReport();
    if (!report) return [];
    return report.offers.filter(item => item.freshnessStatus === 'STALE');
  });

  readonly visibleFreshnessOffers = computed(() => {
    const report = this.staleReport();
    if (!report) return [];
    return this.showAllFreshnessDetails()
      ? report.offers
      : report.offers.filter(item => item.freshnessStatus === 'STALE');
  });

  // --- Compteurs Bento ---
  readonly offeredCount = computed(() => {
    const s = this.mySkills();
    return s.state === 'ready' ? s.value.filter(item => item.type === 'OFFERED').length : null;
  });
  readonly wantedCount = computed(() => {
    const s = this.mySkills();
    return s.state === 'ready' ? s.value.filter(item => item.type === 'WANTED').length : null;
  });
  readonly totalCirclesCount = computed(() => {
    const c = this.swapCircles();
    return c.state === 'ready' ? c.value.directMatchesCount + c.value.triangularCirclesCount : null;
  });

  readonly visibleSkills = computed(() => {
    const s = this.mySkills();
    if (s.state !== 'ready') return [];
    const filter = this.typeFilter();
    return filter === 'ALL' ? s.value : s.value.filter(item => item.type === filter);
  });

  // --- Formulaire déclaration / modification ---
  readonly formOpen = signal(false);
  readonly editingId = signal<number | null>(null);
  readonly selectedSkillId = signal<number | null>(null);
  readonly selectedType = signal<SkillType>('OFFERED');
  readonly selectedLevel = signal<SkillLevel>('INTERMEDIATE');
  readonly description = signal('');
  readonly saving = signal(false);

  // --- Simulateur What-If (« Et si… ? ») ---
  readonly simSkillId = signal<number | null>(null);
  readonly simType = signal<SkillType>('WANTED');
  readonly simLevel = signal<SkillLevel>('INTERMEDIATE');
  readonly simResult = signal<Loadable<SwapSimulationResponse> | null>(null);
  readonly applyingSim = signal(false);

  // --- Confirmation de suppression ---
  readonly confirmDeleteId = signal<number | null>(null);
  readonly deletingId = signal<number | null>(null);

  readonly levelLabels = SKILL_LEVEL_LABELS;
  readonly typeLabels = SKILL_TYPE_LABELS;
  readonly badgeMeta = MENTOR_BADGE_META;
  readonly freshnessMeta = FRESHNESS_META;
  private readonly members = inject(MemberNames);
  /** Nom affiché d'un membre (jamais son identifiant Keycloak). */
  readonly shortMemberId = (userId: string, currentUserId?: string) => this.members.label(userId, currentUserId);

  /** Pré-remplit « Mes échanges » avec le mentor qui enseigne la compétence recherchée par le membre. */
  circleRequestState(circle: SwapCircle) {
    const me = this.currentUserId();
    const incomingHop = circle.hops.find(h => h.toUserId === me) ?? circle.hops[0];
    return incomingHop ? preparedRequestState(incomingHop.fromUserId, incomingHop.skillId) : undefined;
  }

  /** Initiales à 2 lettres d'un membre pour les nœuds du graphe triangulaire SVG. */
  memberInitials(userId: string): string {
    if (userId === this.currentUserId()) {
      return this.auth.user()?.initials || 'MOI';
    }
    const label = this.shortMemberId(userId, this.currentUserId()).trim();
    const parts = label.split(/\s+/).filter(Boolean);
    if (parts.length >= 2) return (parts[0][0] + parts[1][0]).toUpperCase();
    return label.slice(0, 2).toUpperCase() || '?';
  }

  readonly levels: readonly SkillLevel[] = ['BEGINNER', 'INTERMEDIATE', 'EXPERT'];

  constructor() {
    this.loadCatalogOptions();
    this.loadMySkills();
    this.loadSwapCircles();
    this.loadStaleOffers();
  }

  selectTab(tab: MySkillsTab): void {
    this.activeTab.set(tab);
    if (tab === 'circles') this.loadSwapCircles();
  }

  runSimulation(): void {
    const skillId = this.simSkillId();
    if (!skillId) return;
    this.simResult.set({ state: 'loading' });
    this.api
      .simulateSwapCircles(skillId, this.simType(), this.simLevel(), 10)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: value => this.simResult.set({ state: 'ready', value }),
        error: err => this.simResult.set({ state: 'error', message: extractApiError(err) }),
      });
  }

  resetSimulation(): void {
    this.simResult.set(null);
  }

  applySimulatedSkill(sim: SwapSimulationResponse): void {
    if (this.applyingSim() || sim.alreadyDeclared || sim.oppositeTypeConflict) return;
    this.applyingSim.set(true);
    this.notice.set(null);

    this.api
      .declareSkill({
        skillId: sim.skillId,
        type: sim.simulatedType,
        level: sim.simulatedLevel,
        description: '',
      })
      .pipe(
        finalize(() => this.applyingSim.set(false)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: saved => {
          this.simResult.set(null);
          this.notice.set({
            success: true,
            message: `Compétence « ${saved.skillName} » ajoutée à ton profil (${this.typeLabels[saved.type]}) : tes cercles ont été mis à jour !`,
          });
          this.loadMySkills();
          this.loadSwapCircles();
          this.loadStaleOffers();
        },
        error: err => this.notice.set({ success: false, message: extractApiError(err) }),
      });
  }

  loadCatalogOptions(): void {
    this.api
      .searchSkills({ page: 0, size: 100 })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: page => {
          const list = [...page.content];
          this.catalogSkills.set(list);
          if (!this.selectedSkillId() && list.length > 0) {
            this.selectedSkillId.set(list[0].id);
          }
          if (!this.simSkillId() && list.length > 0) {
            const docker = list.find(s => s.name.toLowerCase().includes('docker'));
            this.simSkillId.set(docker ? docker.id : list[0].id);
          }
        },
        error: () => undefined,
      });
  }

  loadMySkills(): void {
    this.mySkills.set({ state: 'loading' });
    this.api
      .getMySkills()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: list => this.mySkills.set({ state: 'ready', value: list }),
        error: err => this.mySkills.set({ state: 'error', message: extractApiError(err) }),
      });
  }

  loadSwapCircles(): void {
    this.swapCircles.set({ state: 'loading' });
    this.api
      .getMySwapCircles(10)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: data => this.swapCircles.set({ state: 'ready', value: data }),
        error: err => this.swapCircles.set({ state: 'error', message: extractApiError(err) }),
      });
  }

  loadStaleOffers(): void {
    this.api
      .getMyStaleOffers(this.staleThresholdDays())
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: report => this.staleReport.set(report),
        error: () => this.staleReport.set(null),
      });
  }

  setStaleThreshold(days: number): void {
    this.staleThresholdDays.set(days);
    this.loadStaleOffers();
  }

  refreshOffer(userSkillId: number, skillName: string): void {
    if (this.refreshingId() !== null) return;
    this.refreshingId.set(userSkillId);
    this.notice.set(null);

    this.api
      .refreshUserSkill(userSkillId)
      .pipe(
        finalize(() => this.refreshingId.set(null)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: () => {
          this.notice.set({
            success: true,
            message: `Disponibilité confirmée pour « ${skillName} » : ton offre est de nouveau à jour.`,
          });
          this.loadMySkills();
          this.loadStaleOffers();
        },
        error: err => this.notice.set({ success: false, message: extractApiError(err) }),
      });
  }

  selectFormType(type: SkillType): void {
    if (this.editingId() !== null) return;
    this.selectedType.set(type);
    this.selectedLevel.set(type === 'WANTED' ? 'BEGINNER' : 'INTERMEDIATE');
  }

  openCreateForm(defaultType: SkillType = 'OFFERED'): void {
    this.editingId.set(null);
    this.selectedType.set(defaultType);
    this.selectedLevel.set(defaultType === 'WANTED' ? 'BEGINNER' : 'INTERMEDIATE');
    this.description.set('');
    if (!this.selectedSkillId() && this.catalogSkills().length > 0) {
      this.selectedSkillId.set(this.catalogSkills()[0].id);
    }
    this.notice.set(null);
    this.formOpen.set(true);
    this.scrollToForm();
  }

  openEditForm(item: UserSkill): void {
    this.editingId.set(item.id);
    this.selectedSkillId.set(item.skillId);
    this.selectedType.set(item.type);
    this.selectedLevel.set(item.level);
    this.description.set(item.description ?? '');
    this.notice.set(null);
    this.formOpen.set(true);
    this.scrollToForm();
  }

  private scrollToForm(): void {
    setTimeout(() => {
      const el = this.document.getElementById('skill-declare-form');
      el?.scrollIntoView?.({ behavior: 'smooth', block: 'start' });
    }, 60);
  }

  closeForm(): void {
    this.formOpen.set(false);
    this.editingId.set(null);
  }

  submitForm(): void {
    const skillId = this.selectedSkillId();
    if (!skillId || this.saving()) return;
    this.saving.set(true);
    this.notice.set(null);

    const payload = {
      skillId,
      type: this.selectedType(),
      level: this.selectedLevel(),
      description: this.description().trim(),
    };

    const editId = this.editingId();
    const request$ = editId ? this.api.updateUserSkill(editId, payload) : this.api.declareSkill(payload);

    request$
      .pipe(
        finalize(() => this.saving.set(false)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: saved => {
          this.formOpen.set(false);
          this.editingId.set(null);
          this.notice.set({
            success: true,
            message: editId
              ? `Compétence « ${saved.skillName} » mise à jour.`
              : `Compétence « ${saved.skillName} » ajoutée à ton profil (${this.typeLabels[saved.type]}).`,
          });
          this.loadMySkills();
          this.loadSwapCircles();
          this.loadStaleOffers();
        },
        error: err => this.notice.set({ success: false, message: extractApiError(err) }),
      });
  }

  confirmDelete(item: UserSkill): void {
    if (this.deletingId() !== null) return;
    this.deletingId.set(item.id);
    this.notice.set(null);

    this.api
      .deleteUserSkill(item.id)
      .pipe(
        finalize(() => {
          this.deletingId.set(null);
          this.confirmDeleteId.set(null);
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: () => {
          this.notice.set({
            success: true,
            message: `Compétence « ${item.skillName} » retirée de ton profil (historique préservé).`,
          });
          this.loadMySkills();
          this.loadSwapCircles();
          this.loadStaleOffers();
        },
        error: err => this.notice.set({ success: false, message: extractApiError(err) }),
      });
  }
}
