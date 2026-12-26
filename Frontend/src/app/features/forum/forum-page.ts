import { Component, DestroyRef, ElementRef, HostListener, computed, inject, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subscription } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { ForumModeration } from './forum-moderation';
import { ForumNewTopic } from './forum-new-topic';
import { ForumPost } from './forum-post';
import {
  AUTHOR_LABELS, DEFAULT_QUERY, ForumStats, Loadable, SORT_LABELS, SkillOption, Topic, TopicAuthor, TopicQuery,
  TopicSort, TopicView, avatarTone, initials,
} from './forum.models';
import { ForumNames } from './forum-names';
import { ForumService, errorMessage } from './forum.service';

const TILE_TONES = ['card-lime', 'card-lavender', '', 'tile-peach'] as const;

/**
 * Page Forum : haut de page (recherche + tuiles par compétence), bandeau des membres les plus utiles,
 * zone « Quelle est ta question ? », barre de filtres et fil des sujets (chargé par pages de 10).
 */
@Component({
  selector: 'app-forum-page',
  imports: [ForumModeration, ForumNewTopic, ForumPost],
  templateUrl: './forum-page.html',
  styleUrl: './forum-page.scss',
})
export class ForumPage {
  private readonly api = inject(ForumService);
  readonly auth = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly feedTop = viewChild<ElementRef<HTMLElement>>('feedTop');
  private feedRequest?: Subscription;

  readonly stats = signal<Loadable<ForumStats>>({ state: 'loading' });
  readonly skills = signal<readonly SkillOption[]>([]);

  /** Filtres appliqués au fil. */
  readonly query = signal<TopicQuery>(DEFAULT_QUERY);
  readonly topics = signal<readonly Topic[]>([]);
  readonly total = signal(0);
  readonly feedState = signal<'loading' | 'ready' | 'error' | 'more'>('loading');
  readonly feedError = signal('');
  readonly hasMore = computed(() => this.topics().length < this.total());

  /** Menu « Filtres » : brouillon modifié dans le menu, appliqué avec « Appliquer ». */
  readonly filtersOpen = signal(false);
  readonly draft = signal<Pick<TopicQuery, 'skillId' | 'author' | 'sort'>>({ skillId: null, author: 'ANYONE', sort: 'RECENT' });
  readonly search = signal('');

  readonly isAdmin = computed(() => this.auth.hasRole('ADMIN'));
  readonly composing = signal(false);
  readonly notice = signal('');

  readonly views: readonly { value: TopicView; label: string }[] = [
    { value: 'ALL', label: 'Tous' },
    { value: 'UNANSWERED', label: 'Sans réponse' },
    { value: 'RESOLVED', label: 'Résolus' },
  ];
  readonly authors = Object.entries(AUTHOR_LABELS) as [TopicAuthor, string][];
  readonly sorts = Object.entries(SORT_LABELS) as [TopicSort, string][];
  readonly tileTones = TILE_TONES;
  readonly initials = initials;
  private readonly names = inject(ForumNames);
  readonly displayName = (name: string | null | undefined, id: string) => this.names.of(name, id);
  readonly avatarTone = avatarTone;

  /** Nombre de filtres actifs dans le menu (pastille sur le bouton). */
  readonly activeCount = computed(() => {
    const q = this.query();
    return (q.skillId ? 1 : 0) + (q.author !== 'ANYONE' ? 1 : 0) + (q.sort !== 'RECENT' ? 1 : 0);
  });

  /** Étiquettes « Filtres actifs » sous la barre, chacune avec sa croix. */
  readonly activeTags = computed(() => {
    const q = this.query();
    const tags: { key: 'skillId' | 'author' | 'sort' | 'q'; label: string }[] = [];
    if (q.skillId) tags.push({ key: 'skillId', label: this.skillName(q.skillId) });
    if (q.author !== 'ANYONE') tags.push({ key: 'author', label: AUTHOR_LABELS[q.author] });
    if (q.sort !== 'RECENT') tags.push({ key: 'sort', label: SORT_LABELS[q.sort] });
    if (q.q.trim()) tags.push({ key: 'q', label: '« ' + q.q.trim() + ' »' });
    return tags;
  });

  readonly firstName = computed(() => {
    const user = this.auth.user();
    return user ? (user.fullName.split(/\s+/)[0] || user.username) : '';
  });

  constructor() {
    this.loadStats();
    this.loadFeed();
    this.api.getSkills().pipe(takeUntilDestroyed()).subscribe({ next: list => this.skills.set(list), error: () => {} });
  }

  // ------------------------------------------------------------ chargement

  loadStats(): void {
    this.stats.set({ state: 'loading' });
    this.api.getStats().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: value => this.stats.set({ state: 'ready', value }),
      error: error => this.stats.set({ state: 'error', message: errorMessage(error, 'Les chiffres du forum sont indisponibles.') }),
    });
  }

  /** Recharge le fil depuis la première page (après un changement de filtre). */
  loadFeed(): void {
    this.feedRequest?.unsubscribe();
    this.feedState.set('loading');
    this.feedRequest = this.api.getTopics({ ...this.query(), page: 0 }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: page => {
        this.topics.set(page.content);
        this.total.set(page.totalElements);
        this.feedState.set('ready');
      },
      error: error => {
        this.feedError.set(errorMessage(error, "Le fil n'a pas pu être chargé."));
        this.feedState.set('error');
      },
    });
  }

  /** « Charger plus de sujets » : page suivante ajoutée à la fin du fil. */
  loadMore(): void {
    if (this.feedState() !== 'ready' || !this.hasMore()) return;
    const page = Math.floor(this.topics().length / 10);
    this.feedState.set('more');
    this.feedRequest = this.api.getTopics({ ...this.query(), page }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: result => {
        const known = new Set(this.topics().map(t => t.id));
        this.topics.update(list => [...list, ...result.content.filter(t => !known.has(t.id))]);
        this.total.set(result.totalElements);
        this.feedState.set('ready');
      },
      error: error => {
        this.feedError.set(errorMessage(error, "La suite du fil n'a pas pu être chargée."));
        this.feedState.set('ready');
      },
    });
  }

  // -------------------------------------------------------------- filtres

  private apply(change: Partial<TopicQuery>): void {
    if ((change.author ?? this.query().author) !== 'ANYONE' && !this.auth.authenticated()) {
      void this.auth.login('/forum');
      return;
    }
    this.query.update(q => ({ ...q, ...change, page: 0 }));
    this.loadFeed();
  }

  setView(view: TopicView): void {
    this.apply({ view });
  }

  /** Clic sur une tuile du haut : filtre le fil sur la compétence et descend jusqu'au fil. */
  pickSkill(skillId: number): void {
    this.apply({ skillId });
    this.scrollToFeed();
  }

  submitSearch(event: Event): void {
    event.preventDefault();
    this.apply({ q: this.search() });
    this.scrollToFeed();
  }

  toggleFilters(): void {
    const q = this.query();
    this.draft.set({ skillId: q.skillId, author: q.author, sort: q.sort });
    this.filtersOpen.update(open => !open);
  }

  setDraft(change: Partial<Pick<TopicQuery, 'skillId' | 'author' | 'sort'>>): void {
    this.draft.update(d => ({ ...d, ...change }));
  }

  selectDraftSkill(event: Event): void {
    const value = (event.target as HTMLSelectElement).value;
    this.setDraft({ skillId: value ? Number(value) : null });
  }

  applyFilters(): void {
    this.filtersOpen.set(false);
    this.apply(this.draft());
  }

  resetFilters(): void {
    this.filtersOpen.set(false);
    this.search.set('');
    this.query.set(DEFAULT_QUERY);
    this.loadFeed();
  }

  removeTag(key: 'skillId' | 'author' | 'sort' | 'q'): void {
    const reset: Record<typeof key, Partial<TopicQuery>> = {
      skillId: { skillId: null }, author: { author: 'ANYONE' }, sort: { sort: 'RECENT' }, q: { q: '' },
    };
    if (key === 'q') this.search.set('');
    this.apply(reset[key]);
  }

  @HostListener('document:keydown.escape')
  closeFilters(): void {
    this.filtersOpen.set(false);
  }

  // ------------------------------------------------------- nouvelle question

  openComposer(): void {
    if (!this.auth.authenticated()) {
      void this.auth.login('/forum');
      return;
    }
    this.composing.set(true);
  }

  topicCreated(topic: Topic): void {
    this.composing.set(false);
    this.notice.set('Ta question est publiée ! Les membres qui maîtrisent « ' + (topic.skillName ?? 'cette compétence') + ' » vont pouvoir te répondre.');
    this.loadFeed();
    this.loadStats();
  }

  // ---------------------------------------------------------------- outils

  skillName(id: number): string {
    const stats = this.stats();
    return this.skills().find(s => s.id === id)?.name
      ?? (stats.state === 'ready' ? stats.value.skills.find(s => s.skillId === id)?.skillName : null)
      ?? 'Compétence #' + id;
  }

  private scrollToFeed(): void {
    queueMicrotask(() => this.feedTop()?.nativeElement.scrollIntoView({ behavior: 'smooth', block: 'start' }));
  }
}
