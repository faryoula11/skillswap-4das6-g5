import { Component, DestroyRef, ElementRef, OnInit, computed, effect, inject, input, output, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AuthService } from '../../core/auth/auth.service';
import { finalize } from 'rxjs';
import { ExchangeIcon } from '../exchange/exchange-icon';
import { Exchange, Loadable, formatDate } from '../exchange/exchange.models';
import { ExchangeState } from '../exchange/exchange-state';
import { AttemptResult, QuizTake as Quiz } from './learning.models';
import { LearningService, learningError } from './learning.service';

/** Passage d'un quiz : questions, envoi, puis résultat. */
@Component({
  selector: 'app-quiz-take',
  imports: [ExchangeIcon, ExchangeState],
  templateUrl: './quiz-take.html',
  styleUrls: ['./learning-shared.scss', './quiz-take.scss'],
})
export class QuizTake implements OnInit {
  private readonly api = inject(LearningService);
  private readonly auth = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);

  readonly quizId = input.required<number>();
  readonly skillName = input.required<string>();
  readonly closed = output<void>();
  /** Émis après chaque envoi corrigé : progression et badges ont pu changer. */
  readonly submitted = output<void>();
  readonly certificateRequested = output<number>();

  readonly quiz = signal<Loadable<Quiz>>({ state: 'loading' });
  /** Échanges terminés de l'apprenant ; `null` si exchange-service ne répond pas. */
  readonly exchanges = signal<readonly Exchange[] | null>([]);
  readonly exchangeId = signal<number | null>(null);
  readonly selected = signal<ReadonlyMap<number, ReadonlySet<number>>>(new Map());
  readonly sending = signal(false);
  readonly error = signal<string | null>(null);
  readonly result = signal<AttemptResult | null>(null);

  private readonly heading = viewChild<ElementRef<HTMLElement>>('heading');
  readonly formatDate = formatDate;

  readonly questions = computed(() => {
    const quiz = this.quiz();
    return quiz.state === 'ready' ? quiz.value.questions : [];
  });
  readonly answered = computed(() => this.questions().filter(({ id }) => this.selected().get(id)?.size).length);
  readonly complete = computed(() => this.answered() === this.questions().length);
  /** Échanges terminés que l'utilisateur a demandés comme apprenant, sur la compétence du quiz. */
  readonly skillExchanges = computed(() => {
    const quiz = this.quiz();
    const exchanges = this.exchanges();
    const userId = this.auth.user()?.id;
    return quiz.state === 'ready' && exchanges
      ? exchanges.filter(({ skillId, requesterKeycloakId }) => skillId === quiz.value.skillId && requesterKeycloakId === userId)
      : [];
  });
  readonly corrections = computed(() => new Map(this.result()?.results.map(({ questionId, correct }) => [questionId, correct])));

  constructor() {
    effect(() => this.heading()?.nativeElement.focus());
  }

  ngOnInit(): void {
    this.load();
    this.api.getCompletedExchanges().pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(exchanges => this.exchanges.set(exchanges));
  }

  load(): void {
    this.quiz.set({ state: 'loading' });
    this.api.takeQuiz(this.quizId()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: value => this.quiz.set({ state: 'ready', value }),
      error: error => this.quiz.set({ state: 'error', message: learningError(error) }),
    });
  }

  toggle(questionId: number, optionId: number): void {
    this.selected.update(current => {
      const options = new Set(current.get(questionId));
      if (!options.delete(optionId)) options.add(optionId);
      return new Map(current).set(questionId, options);
    });
  }

  chooseExchange(event: Event): void {
    const value = Number((event.target as HTMLInputElement | HTMLSelectElement).value);
    this.exchangeId.set(Number.isInteger(value) && value > 0 ? value : null);
  }

  submit(): void {
    if (this.sending() || !this.complete()) return;
    this.sending.set(true);
    this.error.set(null);
    const answers = this.questions().map(({ id }) => ({
      questionId: id, selectedOptionIds: [...(this.selected().get(id) ?? [])],
    }));
    this.api.submitAttempt(this.quizId(), { exchangeId: this.exchangeId(), answers }).pipe(
      finalize(() => this.sending.set(false)),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe({
      next: result => {
        this.result.set(result);
        this.submitted.emit();
      },
      error: error => this.error.set(learningError(error)),
    });
  }

  retry(): void {
    this.result.set(null);
    this.selected.set(new Map());
  }
}
