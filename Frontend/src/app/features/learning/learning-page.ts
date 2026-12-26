import { Component, DestroyRef, ElementRef, WritableSignal, computed, inject, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { Observable, finalize } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { ExchangeIcon, IconName } from '../exchange/exchange-icon';
import { ExchangeState } from '../exchange/exchange-state';
import { Loadable, Skill, formatDate, skillLabel } from '../exchange/exchange.models';
import { Award, createAwardPdf, isPrintable } from './award-pdf';
import { LearningAdmin } from './learning-admin';
import {
  Attempt, Badge, CERTIFICATE_STATUS, Certificate, EarnedBadge, LearningPageResponse, PROGRESS_STATUS, Progress, QuizSummary,
  canRequestCertificate, countLabel,
} from './learning.models';
import { LearningNotice, Notice } from './learning-notice';
import { LearningService, learningError } from './learning.service';
import { linkedInPostUrl, linkedInProfileUrl, publicUrl } from './linkedin';
import { QuizTake } from './quiz-take';

type View = 'quizzes' | 'progress' | 'certificates' | 'admin';

/** Liste paginée : les pages suivantes s'ajoutent à la suite. */
interface Paged<T> {
  readonly items: readonly T[];
  readonly page: number;
  readonly hasMore: boolean;
}

@Component({
  selector: 'app-learning-page',
  imports: [ExchangeIcon, ExchangeState, LearningAdmin, LearningNotice, QuizTake, RouterLink],
  templateUrl: './learning-page.html',
  styleUrls: ['./learning-shared.scss', './learning-page.scss'],
})
export class LearningPage {
  private readonly api = inject(LearningService);
  private readonly auth = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly tabs = viewChild<ElementRef<HTMLElement>>('tabs');

  readonly quizzes = signal<Loadable<Paged<QuizSummary>>>({ state: 'loading' });
  readonly attempts = signal<Loadable<Paged<Attempt>>>({ state: 'loading' });
  readonly progress = signal<Loadable<Progress[]>>({ state: 'loading' });
  readonly badges = signal<Loadable<EarnedBadge[]>>({ state: 'loading' });
  readonly certificates = signal<Loadable<Certificate[]>>({ state: 'loading' });
  /** Paliers proposés ; simple information, masquée si elle ne peut pas être lue. */
  readonly levels = signal<readonly Badge[]>([]);
  /** Catalogue de skill-service ; `null` s'il ne répond pas. */
  readonly skills = signal<readonly Skill[] | null>(null);
  readonly loadingMore = signal(false);

  readonly taking = signal<QuizSummary | null>(null);
  readonly requesting = signal<number | null>(null);
  readonly notice = signal<Notice | null>(null);
  /** PDF en préparation. */
  readonly printing = signal(false);

  readonly view = signal<View>('quizzes');
  readonly views: readonly { value: View; label: string }[] = [
    { value: 'quizzes', label: 'Quiz' },
    { value: 'progress', label: 'Ma progression' },
    { value: 'certificates', label: 'Badges et certificats' },
    // Affichage seulement : learning-service vérifie aussi le rôle.
    ...(this.auth.hasRole('ADMIN') ? [{ value: 'admin' as const, label: 'Gestion' }] : []),
  ];

  readonly progressStatus = PROGRESS_STATUS;
  readonly certificateStatus = CERTIFICATE_STATUS;
  readonly formatDate = formatDate;
  readonly countLabel = countLabel;

  private readonly skillMap = computed(() => new Map((this.skills() ?? []).map(skill => [skill.id, skill])));
  private readonly validated = computed(() => {
    const progress = this.progress();
    return new Set(progress.state === 'ready'
      ? progress.value.filter(({ status }) => status === 'VALIDATED').map(({ skillId }) => skillId) : []);
  });
  readonly statisticCards = computed<{ label: string; icon: IconName; tone: string; value?: number }[]>(() => {
    const badges = this.badges();
    const certificates = this.certificates();
    return [
      { label: 'Compétences validées', icon: 'check', tone: 'card-lime',
        value: this.progress().state === 'ready' ? this.validated().size : undefined },
      { label: 'Badges', icon: 'award', tone: 'card-lavender',
        value: badges.state === 'ready' ? badges.value.length : undefined },
      { label: 'Certificats valides', icon: 'calendar', tone: 'peach',
        value: certificates.state === 'ready' ? certificates.value.filter(({ status }) => status === 'VALID').length : undefined },
    ];
  });

  constructor() {
    this.loadQuizzes();
    this.loadResults();
    this.api.getSkills().pipe(takeUntilDestroyed(this.destroyRef)).subscribe(skills => this.skills.set(skills));
    this.loadLevels();
  }

  loadQuizzes(): void {
    this.loadPage(this.quizzes, page => this.api.getQuizzes(page, 'PUBLISHED'));
  }
  loadAttempts(): void {
    this.loadPage(this.attempts, page => this.api.getMyAttempts(page));
  }
  moreQuizzes(): void {
    this.loadMore(this.quizzes, page => this.api.getQuizzes(page, 'PUBLISHED'));
  }
  moreAttempts(): void {
    this.loadMore(this.attempts, page => this.api.getMyAttempts(page));
  }
  loadProgress(): void {
    this.load(this.progress, this.api.getMyProgress());
  }
  loadBadges(): void {
    this.load(this.badges, this.api.getMyBadges());
  }
  loadCertificates(): void {
    this.load(this.certificates, this.api.getMyCertificates());
  }
  /** Tout ce qui change après une tentative. */
  loadResults(): void {
    this.loadProgress();
    this.loadAttempts();
    this.loadBadges();
    this.loadCertificates();
  }
  /** Un quiz, un badge ou un certificat a changé dans l'onglet Gestion. */
  adminChanged(): void {
    this.loadQuizzes();
    this.loadCertificates();
    this.loadLevels();
  }

  showView(view: View): void {
    this.notice.set(null);
    this.view.set(view);
  }
  /** Flèches du clavier entre les onglets. */
  moveTab(event: Event, step: number): void {
    event.preventDefault();
    const index = this.views.findIndex(({ value }) => value === this.view());
    this.showView(this.views[(index + step + this.views.length) % this.views.length].value);
    this.tabs()?.nativeElement.querySelector<HTMLElement>(`#tab-${this.view()}`)?.focus();
  }

  startQuiz(quiz: QuizSummary): void {
    this.notice.set(null);
    this.taking.set(quiz);
  }

  requestCertificate(attemptId: number): void {
    if (this.requesting() !== null) return;
    this.requesting.set(attemptId);
    this.notice.set(null);
    this.api.requestCertificate(attemptId).pipe(
      finalize(() => this.requesting.set(null)),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe({
      next: ({ code }) => {
        this.taking.set(null);
        this.view.set('certificates');
        this.notice.set({ success: true, message: `Certificat délivré : ${code}` });
        this.loadCertificates();
      },
      error: error => {
        this.taking.set(null);
        this.view.set('progress');
        const message = learningError(error);
        // Le certificat exige un avis sur l'échange : on propose d'aller le laisser.
        const exchange = /avis/i.test(message) ? message.match(/\d+/)?.[0] : undefined;
        this.notice.set({
          success: false, message,
          link: /avis/i.test(message)
            ? { label: 'Laisser mon avis', path: '/avis', queryParams: exchange ? { exchange } : undefined }
            : undefined,
        });
      },
    });
  }

  skillName(skillId: number, name?: string | null): string {
    return name || skillLabel(this.skillMap(), skillId);
  }
  isValidated(skillId: number): boolean {
    return this.validated().has(skillId);
  }
  /** Le titre d'un quiz archivé n'est pas connu ici : son numéro suffit. */
  quizTitle(quizId: number): string {
    const quizzes = this.quizzes();
    const quiz = quizzes.state === 'ready' ? quizzes.value.items.find(({ id }) => id === quizId) : undefined;
    return quiz?.title ?? `Quiz n° ${quizId}`;
  }
  canRequest(attempt: Attempt): boolean {
    const certificates = this.certificates();
    return certificates.state === 'ready' && canRequestCertificate(attempt, certificates.value);
  }

  verifyUrl(certificate: Certificate): string {
    return `${window.location.origin}/certificat/${encodeURIComponent(certificate.code)}`;
  }
  certificatePost(certificate: Certificate): string {
    const link = publicUrl(this.verifyUrl(certificate));
    return linkedInPostUrl([
      `Je viens d'obtenir mon certificat SkillSwap « ${this.skillName(certificate.skillId, certificate.skillName)} » avec un score de ${certificate.score} %.`,
      `Code de vérification : ${certificate.code}${link ? `\n${link}` : ''}`,
      '#SkillSwap #Apprentissage',
    ].join('\n\n'));
  }
  certificateProfile(certificate: Certificate): string {
    return linkedInProfileUrl(certificate, this.skillName(certificate.skillId, certificate.skillName), this.verifyUrl(certificate));
  }
  badgePost(earned: EarnedBadge): string {
    return linkedInPostUrl([
      `Je viens d'obtenir le « ${earned.badge.name} » SkillSwap pour la compétence « ${this.skillName(earned.skillId)} ».`,
      '#SkillSwap #Apprentissage',
    ].join('\n\n'));
  }

  downloadCertificate(certificate: Certificate): void {
    void this.download(`certificat-${certificate.code}.pdf`, {
      kind: 'certificate',
      holder: this.holder(),
      skill: this.printable(this.skillName(certificate.skillId, certificate.skillName), certificate.skillId),
      details: [
        { label: 'Score', value: `${certificate.score} %` },
        ...(certificate.badgeCode ? [{ label: 'Badge', value: this.badgeName(certificate.badgeCode) }] : []),
        { label: 'Délivré le', value: formatDate(certificate.issuedAt) },
        { label: 'Code', value: certificate.code },
      ],
      verifyUrl: this.verifyUrl(certificate),
    });
  }
  downloadBadge(earned: EarnedBadge): void {
    void this.download(`badge-${earned.badge.code.toLowerCase()}-competence-${earned.skillId}.pdf`, {
      kind: 'badge',
      holder: this.holder(),
      skill: this.printable(this.skillName(earned.skillId), earned.skillId),
      badge: earned.badge.name,
      details: [
        { label: 'Score minimum', value: `${earned.badge.minScore} %` },
        { label: 'Obtenu le', value: formatDate(earned.awardedAt) },
      ],
    });
  }

  private async download(filename: string, award: Award): Promise<void> {
    if (this.printing()) return;
    this.printing.set(true);
    this.notice.set(null);
    try {
      (await createAwardPdf(award)).save(filename);
    } catch {
      this.notice.set({ success: false, message: "Le PDF n'a pas pu être créé. Réessaie." });
    } finally {
      this.printing.set(false);
    }
  }
  private holder(): string {
    const user = this.auth.user();
    return user && isPrintable(user.fullName) ? user.fullName : (user?.username ?? '');
  }
  private printable(name: string, skillId: number): string {
    return isPrintable(name) ? name : `Compétence n° ${skillId}`;
  }
  private badgeName(code: string): string {
    return this.levels().find(level => level.code === code)?.name ?? code;
  }

  private loadLevels(): void {
    this.api.getBadges().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: levels => this.levels.set(levels),
      error: () => undefined,
    });
  }

  /** Les données déjà affichées restent visibles pendant une actualisation. */
  private load<T>(target: WritableSignal<Loadable<T>>, request: Observable<T>): void {
    if (target().state !== 'ready') target.set({ state: 'loading' });
    request.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: value => target.set({ state: 'ready', value }),
      error: error => target.set({ state: 'error', message: learningError(error) }),
    });
  }

  private loadPage<T>(target: WritableSignal<Loadable<Paged<T>>>, fetch: (page: number) => Observable<LearningPageResponse<T>>): void {
    if (target().state !== 'ready') target.set({ state: 'loading' });
    fetch(0).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: ({ content, totalPages }) => target.set({ state: 'ready', value: { items: content, page: 0, hasMore: totalPages > 1 } }),
      error: error => target.set({ state: 'error', message: learningError(error) }),
    });
  }

  private loadMore<T extends { readonly id: number }>(
    target: WritableSignal<Loadable<Paged<T>>>, fetch: (page: number) => Observable<LearningPageResponse<T>>,
  ): void {
    const current = target();
    if (current.state !== 'ready' || this.loadingMore()) return;
    const page = current.value.page + 1;
    this.loadingMore.set(true);
    fetch(page).pipe(
      finalize(() => this.loadingMore.set(false)),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe({
      next: ({ content, totalPages }) => {
        // Un élément ajouté entre-temps décale les pages : on écarte ceux déjà affichés.
        const known = new Set(current.value.items.map(({ id }) => id));
        const items = [...current.value.items, ...content.filter(({ id }) => !known.has(id))];
        target.set({ state: 'ready', value: { items, page, hasMore: page + 1 < totalPages } });
      },
      error: error => this.notice.set({ success: false, message: learningError(error) }),
    });
  }
}
