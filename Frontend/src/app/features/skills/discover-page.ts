import { DOCUMENT } from '@angular/common';
import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule, NgForm } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import {
  Category,
  Loadable,
  MARKET_STATUS_META,
  MarketRadarResponse,
  MarketStatus,
  MENTOR_BADGE_META,
  PageResponse,
  SKILL_LEVEL_LABELS,
  Skill,
  SkillDuplicateCandidate,
  SkillPathResponse,
  SkillsStats,
  TopMentor,
  UserSkill,
} from './skills.models';
import { SkillsService, extractApiError } from './skills.service';

type DiscoverTab = 'catalog' | 'radar' | 'mentors' | 'admin';

import { MemberNames } from '../../core/members/member-names';
import { preparedRequestState } from '../exchange/exchange.models';
import { MentorRating } from '../reviews/mentor-rating';

@Component({
  selector: 'app-discover-page',
  imports: [FormsModule, RouterLink, MentorRating],
  templateUrl: './discover-page.html',
  styleUrl: './discover-page.scss',
})
export class DiscoverPage {
  private readonly api = inject(SkillsService);
  private readonly auth = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly document = inject(DOCUMENT);

  readonly authenticated = this.auth.authenticated;
  readonly currentUserId = computed(() => this.auth.user()?.id ?? '');
  readonly isAdmin = computed(() => this.auth.hasRole('ADMIN') || this.auth.hasRole('admin'));

  readonly activeTab = signal<DiscoverTab>('catalog');
  readonly notice = signal<{ readonly success: boolean; readonly message: string } | null>(null);

  // --- Catalogue ---
  readonly categories = signal<Loadable<Category[]>>({ state: 'loading' });
  readonly skillsPage = signal<Loadable<PageResponse<Skill>>>({ state: 'loading' });
  readonly selectedCategoryId = signal<number | null>(null);
  readonly searchQuery = signal('');
  readonly pageIndex = signal(0);

  // --- Mentors & Parcours de prérequis d'une compétence sélectionnée ---
  readonly inspectedSkill = signal<Skill | null>(null);
  readonly skillPath = signal<Loadable<SkillPathResponse>>({ state: 'loading' });
  readonly skillMentors = signal<Loadable<UserSkill[]>>({ state: 'loading' });
  readonly endorsingId = signal<number | null>(null);
  readonly endorsedIds = signal<ReadonlySet<number>>(new Set());

  // --- Market Radar ---
  readonly radar = signal<Loadable<MarketRadarResponse>>({ state: 'loading' });
  readonly radarStatusFilter = signal<MarketStatus | null>(null);
  readonly hideInactiveRadar = signal(false);
  readonly visibleRadarSkills = computed(() => {
    const r = this.radar();
    if (r.state !== 'ready') return [];
    return this.hideInactiveRadar()
      ? r.value.skills.filter(s => s.marketStatus !== 'INACTIF')
      : r.value.skills;
  });
  readonly radarStatuses: readonly { readonly value: MarketStatus | null; readonly label: string }[] = [
    { value: null, label: 'Tous' },
    { value: 'PENURIE_CRITIQUE', label: 'Très recherchées' },
    { value: 'HAUTE_DEMANDE', label: 'Recherchées' },
    { value: 'EQUILIBRE', label: 'Équilibrées' },
    { value: 'SATURE', label: 'Beaucoup de mentors' },
    { value: 'INACTIF', label: 'Aucune déclaration' },
  ];

  // --- Top Mentors ---
  readonly topMentors = signal<Loadable<TopMentor[]>>({ state: 'loading' });
  readonly mentorSkillFilter = signal<number | null>(null);
  readonly allCatalogSkills = signal<readonly Skill[]>([]);

  // --- Espace Admin ---
  readonly stats = signal<Loadable<SkillsStats>>({ state: 'loading' });
  readonly duplicates = signal<Loadable<SkillDuplicateCandidate[]>>({ state: 'loading' });
  readonly mergingSourceId = signal<number | null>(null);
  readonly editingSkillId = signal<number | null>(null);
  readonly editSkillName = signal('');
  readonly editSkillDesc = signal('');
  readonly editSkillCategoryId = signal<number | null>(null);
  readonly statsByCategory = computed(() => {
    const s = this.stats();
    if (s.state !== 'ready') return [];
    return Object.entries(s.value.skillsByCategory).map(([name, count]) => ({ name, count }));
  });
  readonly newCategoryName = signal('');
  readonly newCategoryDesc = signal('');
  readonly newSkillName = signal('');
  readonly newSkillDesc = signal('');
  readonly newSkillCategoryId = signal<number | null>(null);
  readonly adminSaving = signal(false);

  // --- Admin : Gestion des prérequis (SkillPath) ---
  readonly prereqTargetSkillId = signal<number | null>(null);
  readonly prereqSourceSkillId = signal<number | null>(null);
  readonly prereqReason = signal('');
  readonly prereqMandatory = signal(false);
  readonly adminSkillPath = signal<Loadable<SkillPathResponse> | null>(null);

  // --- Libellés partagés ---
  readonly levelLabels = SKILL_LEVEL_LABELS;
  readonly badgeMeta = MENTOR_BADGE_META;
  readonly marketMeta = MARKET_STATUS_META;
  private readonly members = inject(MemberNames);
  /** Nom affiché d'un membre (jamais son identifiant Keycloak). */
  readonly shortMemberId = (userId: string, currentUserId?: string) => this.members.label(userId, currentUserId);
  /** Pré-remplit « Mes échanges » avec le mentor et la compétence ciblés. */
  readonly requestState = preparedRequestState;

  constructor() {
    this.loadCategories();
    this.loadCatalog();
    this.loadRadar();
  }

  selectTab(tab: DiscoverTab): void {
    this.activeTab.set(tab);
    this.notice.set(null);
    if (tab === 'radar') this.loadRadar();
    if (tab === 'mentors' && this.authenticated()) {
      this.loadAllCatalogSkills();
      this.loadTopMentors();
    }
    if (tab === 'admin' && this.isAdmin()) {
      this.loadAllCatalogSkills();
      this.loadStats();
      this.loadDuplicates();
    }
  }

  login(): void {
    void this.auth.login('/decouvrir');
  }

  // --- Catalogue ---
  loadCategories(): void {
    this.categories.set({ state: 'loading' });
    this.api
      .getCategories()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: list => {
          this.categories.set({ state: 'ready', value: list });
          if (!this.newSkillCategoryId() && list.length > 0) {
            this.newSkillCategoryId.set(list[0].id);
          }
        },
        error: err => this.categories.set({ state: 'error', message: extractApiError(err) }),
      });
  }

  loadCatalog(): void {
    this.skillsPage.set({ state: 'loading' });
    this.api
      .searchSkills({
        categoryId: this.selectedCategoryId(),
        q: this.searchQuery(),
        page: this.pageIndex(),
        size: 9,
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: page => this.skillsPage.set({ state: 'ready', value: page }),
        error: err => this.skillsPage.set({ state: 'error', message: extractApiError(err) }),
      });
  }

  selectCategory(categoryId: number | null): void {
    this.selectedCategoryId.set(categoryId);
    this.pageIndex.set(0);
    this.inspectedSkill.set(null);
    this.loadCatalog();
  }

  applySearch(): void {
    this.pageIndex.set(0);
    this.inspectedSkill.set(null);
    this.loadCatalog();
  }

  resetCatalogFilters(): void {
    this.selectedCategoryId.set(null);
    this.searchQuery.set('');
    this.pageIndex.set(0);
    this.loadCatalog();
  }

  goToPage(nextPage: number): void {
    this.pageIndex.set(nextPage);
    this.loadCatalog();
  }

  inspectSkillMentors(skill: Skill): void {
    if (this.inspectedSkill()?.id === skill.id) {
      this.inspectedSkill.set(null);
      return;
    }
    this.inspectedSkill.set(skill);
    this.loadSkillPath(skill.id);
    this.scrollToSkillDrawer();
    if (!this.authenticated()) {
      this.skillMentors.set({ state: 'ready', value: [] });
      return;
    }
    this.skillMentors.set({ state: 'loading' });
    this.api
      .searchUserSkills({ skillId: skill.id, type: 'OFFERED', page: 0, size: 12 })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: page => {
          const items = [...page.content];
          this.skillMentors.set({ state: 'ready', value: items });
          const endorsed = new Set(this.endorsedIds());
          for (const item of items) {
            if (item.endorsedByMe) endorsed.add(item.id);
            else if (item.endorsedByMe === false) endorsed.delete(item.id);
          }
          this.endorsedIds.set(endorsed);
        },
        error: err => this.skillMentors.set({ state: 'error', message: extractApiError(err) }),
      });
  }

  loadSkillPath(skillId: number): void {
    this.skillPath.set({ state: 'loading' });
    this.api
      .getSkillPath(skillId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: path => this.skillPath.set({ state: 'ready', value: path }),
        error: err => this.skillPath.set({ state: 'error', message: extractApiError(err) }),
      });
  }

  private scrollToSkillDrawer(): void {
    setTimeout(() => {
      const el = this.document.getElementById('skill-detail-drawer');
      el?.scrollIntoView?.({ behavior: 'smooth', block: 'start' });
    }, 60);
  }

  openRelatedSkill(skillId: number, skillName: string, categoryName: string): void {
    const page = this.skillsPage();
    const fromPage = page.state === 'ready' ? page.value.content.find(s => s.id === skillId) : undefined;
    const fromAll = this.allCatalogSkills().find(s => s.id === skillId);
    const skill: Skill = fromPage ?? fromAll ?? {
      id: skillId,
      name: skillName,
      description: null,
      categoryId: 0,
      categoryName,
    };
    this.inspectedSkill.set(null);
    this.inspectSkillMentors(skill);
  }

  loadAllCatalogSkills(): void {
    this.api
      .searchSkills({ page: 0, size: 100 })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: page => {
          this.allCatalogSkills.set(page.content);
          if (!this.prereqTargetSkillId() && page.content.length >= 2) {
            this.prereqTargetSkillId.set(page.content[0].id);
            this.prereqSourceSkillId.set(page.content[1].id);
            if (this.activeTab() === 'admin') {
              this.loadAdminSkillPath(page.content[0].id);
            }
          }
        },
        error: () => {
          // Garde la liste précédente si le chargement complet échoue
        },
      });
  }

  isEndorsed(userSkillId: number): boolean {
    return this.endorsedIds().has(userSkillId);
  }

  endorseMentor(userSkillId: number): void {
    if (!this.authenticated() || this.endorsingId() !== null) return;
    this.endorsingId.set(userSkillId);
    this.notice.set(null);

    if (this.isEndorsed(userSkillId)) {
      this.api
        .removeEndorsement(userSkillId)
        .pipe(
          finalize(() => this.endorsingId.set(null)),
          takeUntilDestroyed(this.destroyRef),
        )
        .subscribe({
          next: () => {
            const next = new Set(this.endorsedIds());
            next.delete(userSkillId);
            this.endorsedIds.set(next);
            this.notice.set({ success: true, message: 'Recommandation retirée.' });
            this.refreshAfterEndorsementChange();
          },
          error: err => this.notice.set({ success: false, message: extractApiError(err) }),
        });
      return;
    }

    this.api
      .endorseUserSkill(userSkillId, 'Mentor recommandé via SkillSwap')
      .pipe(
        finalize(() => this.endorsingId.set(null)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: summary => {
          const next = new Set(this.endorsedIds());
          next.add(userSkillId);
          this.endorsedIds.set(next);
          this.notice.set({
            success: true,
            message: `Recommandation ajoutée ! Badge mentor : ${summary.mentorBadgeLabel} (${summary.endorsementCount}).`,
          });
          this.refreshAfterEndorsementChange();
        },
        error: err => {
          if ((err as { status?: number } | null)?.status === 409) {
            const next = new Set(this.endorsedIds());
            next.add(userSkillId);
            this.endorsedIds.set(next);
          }
          this.notice.set({ success: false, message: extractApiError(err) });
        },
      });
  }

  private refreshAfterEndorsementChange(): void {
    const inspected = this.inspectedSkill();
    if (inspected) {
      this.inspectedSkill.set(null);
      this.inspectSkillMentors(inspected);
    }
    if (this.activeTab() === 'mentors') this.loadTopMentors();
  }

  // --- Market Radar ---
  loadRadar(): void {
    this.radar.set({ state: 'loading' });
    this.api
      .getMarketRadar({ status: this.radarStatusFilter() })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: data => this.radar.set({ state: 'ready', value: data }),
        error: err => this.radar.set({ state: 'error', message: extractApiError(err) }),
      });
  }

  selectRadarStatus(status: MarketStatus | null): void {
    this.radarStatusFilter.set(status);
    this.loadRadar();
  }

  demandBarWidth(offered: number, wanted: number): number {
    const total = offered + wanted;
    if (total === 0) return 0;
    return Math.round((wanted / total) * 100);
  }

  // --- Top Mentors ---
  loadTopMentors(): void {
    this.topMentors.set({ state: 'loading' });
    this.api
      .getTopMentors(this.mentorSkillFilter(), 15)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: list => {
          this.topMentors.set({ state: 'ready', value: list });
          const endorsed = new Set(this.endorsedIds());
          for (const item of list) {
            if (item.endorsedByMe) endorsed.add(item.userSkillId);
            else if (item.endorsedByMe === false) endorsed.delete(item.userSkillId);
          }
          this.endorsedIds.set(endorsed);
        },
        error: err => this.topMentors.set({ state: 'error', message: extractApiError(err) }),
      });
  }

  onMentorSkillChange(event: Event): void {
    const raw = (event.target as HTMLSelectElement).value;
    this.mentorSkillFilter.set(raw ? Number(raw) : null);
    this.loadTopMentors();
  }

  // --- Administration ---
  loadStats(): void {
    this.stats.set({ state: 'loading' });
    this.api
      .getStats()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: value => this.stats.set({ state: 'ready', value }),
        error: err => this.stats.set({ state: 'error', message: extractApiError(err) }),
      });
  }

  loadDuplicates(): void {
    this.duplicates.set({ state: 'loading' });
    this.api
      .detectDuplicates()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: list => this.duplicates.set({ state: 'ready', value: list }),
        error: err => this.duplicates.set({ state: 'error', message: extractApiError(err) }),
      });
  }

  mergeDuplicate(candidate: SkillDuplicateCandidate): void {
    if (this.mergingSourceId() !== null) return;
    this.mergingSourceId.set(candidate.sourceSkillId);
    this.notice.set(null);

    this.api
      .mergeSkills(candidate.sourceSkillId, candidate.targetSkillId)
      .pipe(
        finalize(() => this.mergingSourceId.set(null)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: result => {
          this.notice.set({
            success: true,
            message: `Fusion réussie : « ${result.sourceSkillName} » → « ${result.targetSkillName} » (${result.reassignedUserSkills} réaffectation(s), ${result.mergedUserSkills} fusion(s)).`,
          });
          this.loadDuplicates();
          this.loadCatalog();
          this.loadAllCatalogSkills();
          this.loadCategories();
          this.loadStats();
        },
        error: err => this.notice.set({ success: false, message: extractApiError(err) }),
      });
  }

  createCategory(form?: NgForm): void {
    const name = this.newCategoryName().trim();
    if (!name || this.adminSaving()) return;
    this.adminSaving.set(true);
    this.notice.set(null);

    this.api
      .createCategory({ name, description: this.newCategoryDesc().trim() })
      .pipe(
        finalize(() => this.adminSaving.set(false)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: created => {
          this.newCategoryName.set('');
          this.newCategoryDesc.set('');
          form?.resetForm({ newCategoryName: '', newCategoryDesc: '' });
          this.notice.set({ success: true, message: `Catégorie « ${created.name} » créée.` });
          this.loadCategories();
          this.loadStats();
        },
        error: err => this.notice.set({ success: false, message: extractApiError(err) }),
      });
  }

  createSkill(form?: NgForm): void {
    const name = this.newSkillName().trim();
    const categoryId = this.newSkillCategoryId();
    if (!name || !categoryId || this.adminSaving()) return;
    this.adminSaving.set(true);
    this.notice.set(null);

    this.api
      .createSkill({ name, description: this.newSkillDesc().trim(), categoryId })
      .pipe(
        finalize(() => this.adminSaving.set(false)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: created => {
          this.newSkillName.set('');
          this.newSkillDesc.set('');
          form?.resetForm({ newSkillName: '', newSkillDesc: '', newSkillCategoryId: categoryId });
          this.notice.set({ success: true, message: `Compétence « ${created.name} » ajoutée au catalogue.` });
          this.loadCatalog();
          this.loadAllCatalogSkills();
          this.loadCategories();
          this.loadDuplicates();
          this.loadStats();
        },
        error: err => this.notice.set({ success: false, message: extractApiError(err) }),
      });
  }

  startEditSkill(skill: Skill): void {
    this.editingSkillId.set(skill.id);
    this.editSkillName.set(skill.name);
    this.editSkillDesc.set(skill.description ?? '');
    this.editSkillCategoryId.set(skill.categoryId);
    this.notice.set(null);
  }

  cancelEditSkill(): void {
    this.editingSkillId.set(null);
  }

  saveEditSkill(): void {
    const id = this.editingSkillId();
    const name = this.editSkillName().trim();
    const categoryId = this.editSkillCategoryId();
    if (!id || !name || !categoryId || this.adminSaving()) return;
    this.adminSaving.set(true);
    this.notice.set(null);

    this.api
      .updateSkill(id, { name, description: this.editSkillDesc().trim(), categoryId })
      .pipe(
        finalize(() => this.adminSaving.set(false)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: updated => {
          this.editingSkillId.set(null);
          this.notice.set({ success: true, message: `Compétence « ${updated.name} » mise à jour.` });
          this.loadCatalog();
          this.loadAllCatalogSkills();
          this.loadCategories();
          this.loadDuplicates();
          this.loadStats();
        },
        error: err => this.notice.set({ success: false, message: extractApiError(err) }),
      });
  }

  deleteSkill(skill: Skill): void {
    if (this.adminSaving()) return;
    this.adminSaving.set(true);
    this.notice.set(null);

    this.api
      .deleteSkill(skill.id)
      .pipe(
        finalize(() => this.adminSaving.set(false)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: () => {
          if (this.editingSkillId() === skill.id) this.editingSkillId.set(null);
          this.notice.set({ success: true, message: `Compétence « ${skill.name} » supprimée du catalogue.` });
          this.loadCatalog();
          this.loadAllCatalogSkills();
          this.loadCategories();
          this.loadDuplicates();
          this.loadStats();
        },
        error: err => this.notice.set({ success: false, message: extractApiError(err) }),
      });
  }

  deleteCategory(category: Category): void {
    if (this.adminSaving()) return;
    this.adminSaving.set(true);
    this.notice.set(null);
    this.api
      .deleteCategory(category.id)
      .pipe(
        finalize(() => this.adminSaving.set(false)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: () => {
          this.notice.set({ success: true, message: `Catégorie « ${category.name} » supprimée.` });
          this.loadCategories();
          this.loadStats();
        },
        error: err => this.notice.set({ success: false, message: extractApiError(err) }),
      });
  }

  onPrereqTargetChange(skillId: number): void {
    this.prereqTargetSkillId.set(skillId);
    this.loadAdminSkillPath(skillId);
  }

  loadAdminSkillPath(skillId: number): void {
    this.adminSkillPath.set({ state: 'loading' });
    this.api
      .getSkillPath(skillId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: value => this.adminSkillPath.set({ state: 'ready', value }),
        error: err => this.adminSkillPath.set({ state: 'error', message: extractApiError(err) }),
      });
  }

  addPrerequisite(): void {
    const targetId = this.prereqTargetSkillId();
    const prereqId = this.prereqSourceSkillId();
    if (!targetId || !prereqId || this.adminSaving()) return;
    this.adminSaving.set(true);
    this.notice.set(null);

    this.api
      .addPrerequisite(targetId, {
        prerequisiteSkillId: prereqId,
        reason: this.prereqReason().trim(),
        mandatory: this.prereqMandatory(),
      })
      .pipe(
        finalize(() => this.adminSaving.set(false)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: updated => {
          this.prereqReason.set('');
          this.prereqMandatory.set(false);
          this.adminSkillPath.set({ state: 'ready', value: updated });
          this.notice.set({ success: true, message: `Prérequis ajouté au parcours de « ${updated.skillName} ».` });
        },
        error: err => this.notice.set({ success: false, message: extractApiError(err) }),
      });
  }

  removePrerequisite(targetId: number, prerequisiteSkillId: number): void {
    if (this.adminSaving()) return;
    this.adminSaving.set(true);
    this.notice.set(null);

    this.api
      .removePrerequisite(targetId, prerequisiteSkillId)
      .pipe(
        finalize(() => this.adminSaving.set(false)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: () => {
          this.notice.set({ success: true, message: 'Prérequis retiré du parcours.' });
          this.loadAdminSkillPath(targetId);
        },
        error: err => this.notice.set({ success: false, message: extractApiError(err) }),
      });
  }
}
