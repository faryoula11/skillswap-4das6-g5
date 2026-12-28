import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Observable, forkJoin, map } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { Answer, Loadable, Topic, avatarTone, initials, skillLabel, timeAgo } from './forum.models';
import { ForumNames } from './forum-names';
import { ForumService, errorMessage } from './forum.service';

/** Ce qui est signalé : le sujet ou une réponse. */
type ReportTarget = { readonly type: 'TOPIC' | 'ANSWER'; readonly id: number };

/**
 * Page d'un sujet (/forum/:id) : la question, ses réponses (meilleure réponse d'abord, puis par score),
 * les votes, le choix de la meilleure réponse, les signalements et le formulaire de réponse.
 */
@Component({
  selector: 'app-forum-topic-page',
  imports: [RouterLink],
  templateUrl: './forum-topic-page.html',
  styleUrl: './forum-topic-page.scss',
})
export class ForumTopicPage {
  private readonly api = inject(ForumService);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  readonly auth = inject(AuthService);

  /** Identifiant du sujet, lu dans l'URL /forum/:id. */
  readonly id = signal('');

  readonly data = signal<Loadable<{ topic: Topic; answers: readonly Answer[] }>>({ state: 'loading' });
  readonly reply = signal('');
  readonly sending = signal(false);
  /** Longueur minimale d'une réponse : réglée dans le Config Server, 10 par défaut. */
  readonly minAnswerLength = signal(10);
  readonly message = signal<{ success: boolean; text: string } | null>(null);
  readonly reporting = signal<ReportTarget | null>(null);
  readonly reportReason = signal('');
  /** Action en cours (une seule à la fois), pour désactiver les boutons. */
  readonly busy = signal(false);

  readonly me = computed(() => this.auth.user()?.id ?? null);
  readonly isAdmin = computed(() => this.auth.hasRole('ADMIN'));
  readonly topic = computed(() => { const d = this.data(); return d.state === 'ready' ? d.value.topic : null; });
  readonly isAuthor = computed(() => !!this.topic() && this.topic()!.authorId === this.me());
  readonly canModerate = computed(() => this.isAuthor() || this.isAdmin());

  private readonly names = inject(ForumNames);
  readonly displayName = (name: string | null | undefined, id: string) => this.names.of(name, id);
  readonly initials = initials;
  readonly avatarTone = avatarTone;
  readonly timeAgo = timeAgo;
  readonly skillLabel = skillLabel;

  constructor() {
    this.api.rules().pipe(takeUntilDestroyed()).subscribe({
      next: rules => this.minAnswerLength.set(rules.minAnswerLength),
      error: () => undefined,
    });
    inject(ActivatedRoute).paramMap
      .pipe(map(params => params.get('id') ?? ''), takeUntilDestroyed())
      .subscribe(id => {
        this.id.set(id);
        this.reporting.set(null);
        this.message.set(null);
        this.load();
      });
  }

  load(): void {
    const id = Number(this.id());
    this.data.set({ state: 'loading' });
    forkJoin({ topic: this.api.getTopic(id), answers: this.api.getAnswers(id) })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: ({ topic, answers }) => this.data.set({ state: 'ready', value: { topic, answers: answers.content } }),
        error: error => this.data.set({ state: 'error', message: errorMessage(error, "Ce sujet n'a pas pu être chargé.") }),
      });
  }

  private requireLogin(): boolean {
    if (this.auth.authenticated()) return true;
    void this.auth.login('/forum/' + this.id());
    return false;
  }

  /** Lance une action, affiche son résultat, puis recharge la discussion. */
  private run<T>(action: Observable<T>, success: string, after?: (value: T) => void): void {
    if (this.busy()) return;
    this.busy.set(true);
    this.message.set(null);
    action.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: value => {
        this.busy.set(false);
        this.message.set({ success: true, text: success });
        if (after) after(value); else this.load();
      },
      error: error => {
        this.busy.set(false);
        this.message.set({ success: false, text: errorMessage(error, "L'action n'a pas pu être effectuée.") });
      },
    });
  }

  sendReply(): void {
    if (!this.requireLogin() || this.sending()) return;
    const content = this.reply().trim();
    if (content.length < this.minAnswerLength()) {
      this.message.set({
        success: false,
        text: `Ta réponse est trop courte : au moins ${this.minAnswerLength()} caractères.`,
      });
      return;
    }
    this.sending.set(true);
    this.api.addAnswer(Number(this.id()), content).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.sending.set(false);
        this.reply.set('');
        this.message.set({ success: true, text: 'Ta réponse est publiée. Merci pour ton aide !' });
        this.load();
      },
      error: error => {
        this.sending.set(false);
        this.message.set({ success: false, text: errorMessage(error, "Ta réponse n'a pas pu être publiée.") });
      },
    });
  }

  vote(answer: Answer, value: 1 | -1): void {
    if (!this.requireLogin()) return;
    this.run(this.api.vote(answer.id, value), value === 1 ? 'Merci pour ton vote.' : 'Vote enregistré.');
  }

  accept(answer: Answer): void {
    this.run(this.api.acceptAnswer(answer.id), 'Meilleure réponse choisie : le sujet est résolu.');
  }

  deleteAnswer(answer: Answer): void {
    if (!confirm('Supprimer cette réponse ?')) return;
    this.run(this.api.deleteAnswer(answer.id), 'Réponse supprimée.');
  }

  closeTopic(): void {
    this.run(this.api.closeTopic(Number(this.id())), 'Le sujet est fermé : on ne peut plus y répondre.');
  }

  deleteTopic(): void {
    if (!confirm('Supprimer définitivement ce sujet et ses réponses ?')) return;
    this.run(this.api.deleteTopic(Number(this.id())), 'Sujet supprimé.', () => void this.router.navigate(['/forum']));
  }

  openReport(target: ReportTarget): void {
    if (!this.requireLogin()) return;
    this.reportReason.set('');
    this.reporting.set(target);
  }

  sendReport(): void {
    const target = this.reporting();
    const reason = this.reportReason().trim();
    if (!target) return;
    if (reason.length < 5) {
      this.message.set({ success: false, text: 'Explique la raison du signalement (5 caractères minimum).' });
      return;
    }
    this.run(this.api.report(target.type, target.id, reason), 'Merci, ton signalement a été envoyé aux administrateurs.',
      () => this.reporting.set(null));
  }
}
