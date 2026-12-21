import { Component, DestroyRef, ElementRef, Injector, OnInit, afterNextRender, computed, inject, input, output, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AbstractControl, FormBuilder, FormControl, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { Observable, finalize } from 'rxjs';
import { ExchangeState } from '../exchange/exchange-state';
import { Skill } from '../exchange/exchange.models';
import { QUIZ_STATUS, Question, Quiz, countLabel } from './learning.models';
import { LearningNotice, Notice } from './learning-notice';
import { LearningService, learningError } from './learning.service';

const MIN_OPTIONS = 2;
const MAX_OPTIONS = 6;
const notBlank = Validators.pattern(/\S/);

/** Même règle que le backend : au moins une bonne et une mauvaise réponse. */
export function mixedAnswers(control: AbstractControl): ValidationErrors | null {
  const options = control.value as readonly { correct: boolean }[];
  return options.some(({ correct }) => correct) && options.some(({ correct }) => !correct) ? null : { mixedAnswers: true };
}

/** Création et modification d'un quiz et de ses questions. Un quiz publié ou archivé est en lecture seule. */
@Component({
  selector: 'app-quiz-editor',
  imports: [ExchangeState, LearningNotice, ReactiveFormsModule],
  templateUrl: './quiz-editor.html',
  styleUrls: ['./learning-shared.scss', './quiz-editor.scss'],
})
export class QuizEditor implements OnInit {
  private readonly api = inject(LearningService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly fb = inject(FormBuilder).nonNullable;
  private readonly injector = inject(Injector);
  private readonly questionContent = viewChild<ElementRef<HTMLElement>>('questionContent');

  /** `null` pour créer un quiz. */
  readonly quizId = input.required<number | null>();
  readonly skills = input.required<readonly Skill[] | null>();
  readonly closed = output<void>();
  readonly changed = output<void>();

  readonly quiz = signal<Quiz | null>(null);
  readonly loadError = signal<string | null>(null);
  readonly running = signal(false);
  readonly notice = signal<Notice | null>(null);
  readonly questionEditing = signal<number | 'new' | null>(null);
  readonly deletingQuestion = signal<number | null>(null);

  readonly editable = computed(() => (this.quiz()?.status ?? 'DRAFT') === 'DRAFT');
  readonly quizStatus = QUIZ_STATUS;
  readonly countLabel = countLabel;
  readonly minOptions = MIN_OPTIONS;
  readonly maxOptions = MAX_OPTIONS;

  readonly form = this.fb.group({
    skillId: new FormControl<number | null>(null, [Validators.required, Validators.min(1)]),
    title: ['', [Validators.required, notBlank, Validators.minLength(3), Validators.maxLength(150)]],
    description: ['', Validators.maxLength(1000)],
    passingScore: [70, [Validators.required, Validators.min(1), Validators.max(100)]],
  });
  readonly questionForm = this.fb.group({
    content: ['', [Validators.required, notBlank, Validators.maxLength(500)]],
    points: [1, [Validators.required, Validators.min(1), Validators.max(10)]],
    options: this.fb.array([this.option()], mixedAnswers),
  });

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    const id = this.quizId();
    if (id === null) return;
    this.loadError.set(null);
    this.api.getQuiz(id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: quiz => this.show(quiz),
      error: error => this.loadError.set(learningError(error)),
    });
  }

  save(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid) return;
    const { skillId, title, description, passingScore } = this.form.getRawValue();
    const request = { skillId: Number(skillId), title: title.trim(), description: description.trim() || null, passingScore };
    const quiz = this.quiz();
    this.run(quiz ? this.api.updateQuiz(quiz.id, request) : this.api.createQuiz(request),
      quiz ? 'Quiz enregistré.' : 'Brouillon créé. Ajoute maintenant tes questions.', saved => {
        this.show(saved);
        if (!quiz) this.openQuestion(null);
      });
  }

  publish(quiz: Quiz): void {
    this.run(this.api.changeQuizStatus(quiz.id, 'publish'), 'Quiz publié : les apprenants peuvent le passer.', saved => {
      this.questionEditing.set(null);
      this.show(saved);
    });
  }

  openQuestion(question: Question | null): void {
    const options = question?.options ?? [{ label: '', correct: true }, { label: '', correct: false }];
    this.questionForm.controls.options.clear();
    for (const { label, correct } of options) this.questionForm.controls.options.push(this.option(label, correct));
    this.questionForm.controls.content.reset(question?.content ?? '');
    this.questionForm.controls.points.reset(question?.points ?? 1);
    this.deletingQuestion.set(null);
    this.questionEditing.set(question?.id ?? 'new');
    // Le formulaire s'ouvre sous la liste : le focus y amène l'utilisateur.
    afterNextRender(() => this.questionContent()?.nativeElement.focus(), { injector: this.injector });
  }
  addOption(): void {
    if (this.questionForm.controls.options.length < MAX_OPTIONS) this.questionForm.controls.options.push(this.option());
  }
  removeOption(index: number): void {
    if (this.questionForm.controls.options.length > MIN_OPTIONS) this.questionForm.controls.options.removeAt(index);
  }

  saveQuestion(): void {
    const quiz = this.quiz();
    const target = this.questionEditing();
    this.questionForm.markAllAsTouched();
    if (!quiz || target === null || this.questionForm.invalid) return;
    const { content, points, options } = this.questionForm.getRawValue();
    const request = { content: content.trim(), points, options: options.map(({ label, correct }) => ({ label: label.trim(), correct })) };
    this.run(target === 'new' ? this.api.addQuestion(quiz.id, request) : this.api.updateQuestion(target, request),
      'Question enregistrée.', saved => {
        this.setQuestions(target === 'new'
          ? [...quiz.questions, saved]
          : quiz.questions.map(question => (question.id === target ? saved : question)));
        this.questionEditing.set(null);
      });
  }

  deleteQuestion(id: number): void {
    this.run(this.api.deleteQuestion(id), 'Question supprimée.', () => {
      this.setQuestions(this.quiz()?.questions.filter(question => question.id !== id) ?? []);
      this.deletingQuestion.set(null);
      if (this.questionEditing() === id) this.questionEditing.set(null);
    });
  }

  private option(label = '', correct = false) {
    return this.fb.group({ label: [label, [Validators.required, notBlank, Validators.maxLength(300)]], correct: [correct] });
  }
  private show(quiz: Quiz): void {
    this.quiz.set(quiz);
    this.form.reset({ skillId: quiz.skillId, title: quiz.title, description: quiz.description ?? '', passingScore: quiz.passingScore });
    if (quiz.status !== 'DRAFT') this.form.disable();
  }
  private setQuestions(questions: readonly Question[]): void {
    this.quiz.update(quiz => quiz && { ...quiz, questions });
  }

  private run<T>(request: Observable<T>, message: string, done: (value: T) => void): void {
    if (this.running()) return;
    this.running.set(true);
    this.notice.set(null);
    request.pipe(
      finalize(() => this.running.set(false)),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe({
      next: value => {
        done(value);
        this.notice.set({ success: true, message });
        this.changed.emit();
      },
      error: error => this.notice.set({ success: false, message: learningError(error) }),
    });
  }
}
