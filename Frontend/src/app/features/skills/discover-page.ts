import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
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
  SkillsStats,
  TopMentor,
  UserSkill,
  shortMemberId,
} from './skills.models';
import { SkillsService, extractApiError } from './skills.service';

type DiscoverTab = 'catalog' | 'radar' | 'mentors' | 'admin';

@Component({
  selector: 'app-discover-page',
  imports: [FormsModule, RouterLink],
  templateUrl: './discover-page.html',
  styleUrl: './discover-page.scss',
})
export class DiscoverPage {
  private readonly api = inject(SkillsService);
  private readonly auth = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);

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

  // --- Mentors d'une compétence sélectionnée ---
  readonly inspectedSkill = signal<Skill | null>(null);
  readonly skillMentors = signal<Loadable<UserSkill[]>>({ state: 'loading' });
  readonly endorsingId = signal<number | null>(null);

  // --- Market Radar ---
  readonly radar = signal<Loadable<MarketRadarResponse>>({ state: 'loading' });
  readonly radarStatusFilter = signal<MarketStatus | null>(null);
  readonly radarStatuses: readonly { readonly value: MarketStatus | null; readonly label: string }[] = [
    { value: null, label: 'Tous' },
    { value: 'PENURIE_CRITIQUE', label: 'Pénurie critique' },
    { value: 'HAUTE_DEMANDE', label: 'Haute demande' },
    { value: 'EQUILIBRE', label: 'Équilibré' },
    { value: 'SATURE', label: 'Offre abondante' },
  ];

  // --- Top Mentors ---
  readonly topMentors = signal<Loadable<TopMentor[]>>({ state: 'loading' });
  readonly mentorSkillFilter = signal<number | null>(null);

  // --- Espace Admin ---
  readonly stats = signal<Loadable<SkillsStats>>({ state: 'loading' });
  readonly duplicates = signal<Loadable<SkillDuplicateCandidate[]>>({ state: 'loading' });
  readonly mergingSourceId = signal<number | null>(null);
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

  // --- Libellés partagés ---
  readonly levelLabels = SKILL_LEVEL_LABELS;
  readonly badgeMeta = MENTOR_BADGE_META;
  readonly marketMeta = MARKET_STATUS_META;
  readonly shortMemberId = shortMemberId;

  constructor() {
    this.loadCategories();
    this.loadCatalog();
    this.loadRadar();
  }

  selectTab(tab: DiscoverTab): void {
    this.activeTab.set(tab);
    this.notice.set(null);
    if (tab === 'radar') this.loadRadar();
    if (tab === 'mentors' && this.authenticated()) this.loadTopMentors();
    if (tab === 'admin' && this.isAdmin()) {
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
    if (!this.authenticated()) {
      this.skillMentors.set({ state: 'ready', value: [] });
      return;
    }
    this.skillMentors.set({ state: 'loading' });
    this.api
      .searchUserSkills({ skillId: skill.id, type: 'OFFERED', page: 0, size: 12 })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: page => this.skillMentors.set({ state: 'ready', value: [...page.content] }),
        error: err => this.skillMentors.set({ state: 'error', message: extractApiError(err) }),
      });
  }

  endorseMentor(userSkillId: number): void {
    if (!this.authenticated() || this.endorsingId() !== null) return;
    this.endorsingId.set(userSkillId);
    this.notice.set(null);

    this.api
      .endorseUserSkill(userSkillId, 'Mentor recommandé via SkillSwap')
      .pipe(
        finalize(() => this.endorsingId.set(null)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: summary => {
          this.notice.set({
            success: true,
            message: `Recommandation ajoutée ! Badge mentor : ${summary.mentorBadgeLabel} (${summary.endorsementCount}).`,
          });
          const inspected = this.inspectedSkill();
          if (inspected) {
            this.inspectedSkill.set(null);
            this.inspectSkillMentors(inspected);
          }
          if (this.activeTab() === 'mentors') this.loadTopMentors();
        },
        error: err => this.notice.set({ success: false, message: extractApiError(err) }),
      });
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
        next: list => this.topMentors.set({ state: 'ready', value: list }),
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
          this.loadCategories();
          this.loadStats();
        },
        error: err => this.notice.set({ success: false, message: extractApiError(err) }),
      });
  }

  createCategory(): void {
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
          this.notice.set({ success: true, message: `Catégorie « ${created.name} » créée.` });
          this.loadCategories();
          this.loadStats();
        },
        error: err => this.notice.set({ success: false, message: extractApiError(err) }),
      });
  }

  createSkill(): void {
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
          this.notice.set({ success: true, message: `Compétence « ${created.name} » ajoutée au catalogue.` });
          this.loadCatalog();
          this.loadCategories();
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
}
