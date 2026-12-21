import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { Loadable, SKILL_LEVEL_LABELS, Skill, SkillLevel, shortMemberId } from '../skills/skills.models';
import { SkillsService } from '../skills/skills.service';
import {
  GraphStats,
  RecommendationsService,
  RecommendedSkill,
  RecommendedTeacher,
  recommendationError,
} from './recommendations.service';

@Component({
  selector: 'app-recommendations-page',
  imports: [RouterLink],
  templateUrl: './recommendations-page.html',
  styleUrl: './recommendations-page.scss',
})
export class RecommendationsPage {
  private readonly api = inject(RecommendationsService);
  private readonly skillsApi = inject(SkillsService);
  private readonly auth = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);

  readonly currentUserId = computed(() => this.auth.user()?.id ?? '');
  readonly isAdmin = computed(() => this.auth.hasRole('ADMIN') || this.auth.hasRole('admin'));

  readonly recommendedSkills = signal<Loadable<RecommendedSkill[]>>({ state: 'loading' });
  readonly catalogSkills = signal<Skill[]>([]);
  readonly selectedSkillId = signal<number | null>(null);
  readonly teachers = signal<Loadable<RecommendedTeacher[]>>({ state: 'ready', value: [] });
  readonly graphStats = signal<Loadable<GraphStats>>({ state: 'loading' });

  readonly shortMemberId = shortMemberId;

  constructor() {
    this.loadAll();
  }

  loadAll(): void {
    this.loadRecommendedSkills();
    this.loadCatalog();
    if (this.isAdmin()) this.loadGraphStats();
  }

  loadRecommendedSkills(): void {
    this.recommendedSkills.set({ state: 'loading' });
    this.api
      .getRecommendedSkills(6)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: list => {
          this.recommendedSkills.set({ state: 'ready', value: list });
          if (!this.selectedSkillId() && list.length > 0) {
            this.selectSkillForTeachers(list[0].skillId);
          }
        },
        error: err => this.recommendedSkills.set({ state: 'error', message: recommendationError(err) }),
      });
  }

  loadCatalog(): void {
    this.skillsApi
      .searchSkills({ page: 0, size: 100 })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: page => {
          const list = [...page.content];
          this.catalogSkills.set(list);
          if (!this.selectedSkillId() && list.length > 0) {
            this.selectSkillForTeachers(list[0].id);
          }
        },
        error: () => undefined,
      });
  }

  onSkillSelectChange(event: Event): void {
    const id = Number((event.target as HTMLSelectElement).value);
    if (id > 0) this.selectSkillForTeachers(id);
  }

  selectSkillForTeachers(skillId: number): void {
    this.selectedSkillId.set(skillId);
    this.teachers.set({ state: 'loading' });
    this.api
      .getRecommendedTeachers(skillId, 6)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: list => this.teachers.set({ state: 'ready', value: list }),
        error: err => this.teachers.set({ state: 'error', message: recommendationError(err) }),
      });
  }

  loadGraphStats(): void {
    this.graphStats.set({ state: 'loading' });
    this.api
      .getGraphStats()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: data => this.graphStats.set({ state: 'ready', value: data }),
        error: err => this.graphStats.set({ state: 'error', message: recommendationError(err) }),
      });
  }

  formatLevel(level: string): string {
    return SKILL_LEVEL_LABELS[level as SkillLevel] ?? level;
  }
}
