import { Component, DestroyRef, OnInit, inject, input, output, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Observable, finalize } from 'rxjs';
import { ExchangeState } from '../exchange/exchange-state';
import { Loadable, Skill, formatDate } from '../exchange/exchange.models';
import { Badge, CERTIFICATE_STATUS, Certificate, QUIZ_STATUS, QuizStatus, QuizSummary, countLabel } from './learning.models';
import { LearningNotice, Notice } from './learning-notice';
import { LearningService, learningError } from './learning.service';
import { QuizEditor } from './quiz-editor';

/** Suppression ou révocation en attente de confirmation. */
interface Choice {
  readonly kind: 'quiz' | 'badge' | 'certificate';
  readonly id: number;
}

/** Onglet Gestion, réservé au rôle ADMIN : quiz, badges et certificats. */
@Component({
  selector: 'app-learning-admin',
  imports: [ExchangeState, LearningNotice, QuizEditor, ReactiveFormsModule],
  templateUrl: './learning-admin.html',
  styleUrls: ['./learning-shared.scss', './learning-admin.scss'],
})
export class LearningAdmin implements OnInit {
  private readonly api = inject(LearningService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly fb = inject(FormBuilder).nonNullable;

  readonly skills = input.required<readonly Skill[] | null>();
  readonly changed = output<void>();

  readonly quizzes = signal<Loadable<readonly QuizSummary[]>>({ state: 'loading' });
  readonly page = signal(0);
  readonly totalPages = signal(0);
  readonly status = signal<QuizStatus | ''>('');
  readonly badges = signal<Loadable<readonly Badge[]>>({ state: 'loading' });
  readonly certificates = signal<Loadable<readonly Certificate[]>>({ state: 'loading' });

  /** Quiz ouvert dans l'éditeur : un numéro, ou `new` pour une création. */
  readonly editing = signal<number | 'new' | null>(null);
  readonly badgeEditing = signal<number | 'new' | null>(null);
  readonly choice = signal<Choice | null>(null);
  readonly running = signal(false);
  readonly notice = signal<Notice | null>(null);

  readonly badgeForm = this.fb.group({
    code: ['', [Validators.required, Validators.pattern(/^[A-Z0-9_]{2,30}$/)]],
    name: ['', [Validators.required, Validators.pattern(/\S/), Validators.maxLength(80)]],
    description: ['', Validators.maxLength(300)],
    minScore: [70, [Validators.required, Validators.min(1), Validators.max(100)]],
  });

  readonly quizStatus = QUIZ_STATUS;
  readonly certificateStatus = CERTIFICATE_STATUS;
  readonly statusOptions = Object.entries(QUIZ_STATUS).map(([value, { label }]) => ({ value, label }));
  readonly formatDate = formatDate;
  readonly countLabel = countLabel;

  ngOnInit(): void {
    this.loadQuizzes();
    this.loadBadges();
    this.loadCertificates();
  }

  loadQuizzes(page = this.page()): void {
    this.api.getQuizzes(page, this.status() || undefined).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: ({ content, totalPages }) => {
        // La dernière page peut disparaître après une suppression.
        if (!content.length && page > 0) return this.loadQuizzes(page - 1);
        this.page.set(page);
        this.totalPages.set(totalPages);
        this.quizzes.set({ state: 'ready', value: content });
      },
      error: error => this.quizzes.set({ state: 'error', message: learningError(error) }),
    });
  }
  loadBadges(): void {
    this.api.getBadges().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: value => this.badges.set({ state: 'ready', value }),
      error: error => this.badges.set({ state: 'error', message: learningError(error) }),
    });
  }
  loadCertificates(): void {
    this.api.getAllCertificates().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: value => this.certificates.set({ state: 'ready', value }),
      error: error => this.certificates.set({ state: 'error', message: learningError(error) }),
    });
  }

  selectStatus(event: Event): void {
    this.status.set((event.target as HTMLSelectElement).value as QuizStatus | '');
    this.loadQuizzes(0);
  }
  skillName(id: number): string {
    return this.skills()?.find(skill => skill.id === id)?.name ?? `Compétence n° ${id}`;
  }
  isChosen(kind: Choice['kind'], id: number): boolean {
    const choice = this.choice();
    return choice?.kind === kind && choice.id === id;
  }

  openEditor(target: number | 'new'): void {
    this.notice.set(null);
    this.choice.set(null);
    this.editing.set(target);
  }
  editorChanged(): void {
    this.loadQuizzes();
    this.changed.emit();
  }

  archive(quiz: QuizSummary): void {
    this.run(this.api.changeQuizStatus(quiz.id, 'archive'), `« ${quiz.title} » est archivé.`, () => this.loadQuizzes());
  }
  deleteQuiz(quiz: QuizSummary): void {
    this.run(this.api.deleteQuiz(quiz.id), `« ${quiz.title} » est supprimé.`, () => this.loadQuizzes());
  }
  deleteBadge(badge: Badge): void {
    this.run(this.api.deleteBadge(badge.id), `« ${badge.name} » est supprimé.`, () => this.loadBadges());
  }
  revoke(certificate: Certificate, reason: string): void {
    if (!reason.trim()) return;
    this.run(this.api.revokeCertificate(certificate.id, reason.trim()), `Le certificat ${certificate.code} est révoqué.`,
      () => this.loadCertificates());
  }

  openBadge(badge: Badge | null): void {
    this.badgeForm.reset(badge
      ? { code: badge.code, name: badge.name, description: badge.description ?? '', minScore: badge.minScore }
      : undefined);
    this.badgeEditing.set(badge?.id ?? 'new');
  }
  saveBadge(): void {
    const target = this.badgeEditing();
    this.badgeForm.markAllAsTouched();
    if (this.badgeForm.invalid || target === null) return;
    const { code, name, description, minScore } = this.badgeForm.getRawValue();
    const request = { code, name: name.trim(), description: description.trim() || null, minScore };
    this.run(this.api.saveBadge(request, target === 'new' ? undefined : target), `« ${request.name} » est enregistré.`, () => {
      this.badgeEditing.set(null);
      this.loadBadges();
    });
  }

  private run(request: Observable<unknown>, message: string, done: () => void): void {
    if (this.running()) return;
    this.running.set(true);
    this.notice.set(null);
    request.pipe(
      finalize(() => this.running.set(false)),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe({
      next: () => {
        this.choice.set(null);
        this.notice.set({ success: true, message });
        done();
        this.changed.emit();
      },
      error: error => this.notice.set({ success: false, message: learningError(error) }),
    });
  }
}
