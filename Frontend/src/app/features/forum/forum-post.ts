import { Component, computed, input, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ForumNames } from './forum-names';
import { Topic, avatarTone, initials, skillLabel, timeAgo } from './forum.models';

/** Une « publication » du fil : un sujet, avec l'aperçu de sa meilleure réponse s'il est résolu. */
@Component({
  selector: 'app-forum-post',
  imports: [RouterLink],
  template: `
    @let t = topic();
    <article class="card card-interactive post">
      <header class="who">
        <span [class]="'avatar ' + tone()" aria-hidden="true">{{ authorInitials() }}</span>
        <div><b>{{ author() }}</b><small>{{ ago() }}</small></div>
        <div class="badges">
          <span class="badge badge-info">{{ skill() }}</span>
          @if (t.acceptedAnswerId) { <span class="badge badge-success">Résolu</span> }
          @else if (t.answerCount === 0) { <span class="badge badge-warning">Sans réponse</span> }
          @else if (t.status === 'CLOSED') { <span class="badge">Fermé</span> }
          @else { <span class="badge">Ouvert</span> }
        </div>
      </header>

      <h3><a [routerLink]="['/forum', t.id]" class="stretched">{{ t.title }}</a></h3>
      <p class="excerpt">{{ t.content }}</p>

      @if (t.exchangeId) {
        <p class="linked">🔗 Question liée à un échange de compétence (échange n° {{ t.exchangeId }})</p>
      }

      @if (t.acceptedAnswer; as best) {
        <div class="best">
          <div class="best-head">
            <span class="avatar small ink" aria-hidden="true">{{ bestInitials() }}</span>
            <b>{{ bestAuthor() }}</b>
            @if (best.expert) { <span class="badge expert">★ Expert</span> }
            <span class="best-label">✓ Meilleure réponse</span>
          </div>
          <p>{{ best.content }}</p>
        </div>
      }

      <footer class="actions">
        <span>💬 {{ t.answerCount === 0 ? 'Répondre en premier' : t.answerCount + (t.answerCount === 1 ? ' réponse' : ' réponses') }}</span>
        <span class="open">Ouvrir la discussion →</span>
      </footer>
    </article>
  `,
  styles: `
    .post { position: relative; display: grid; gap: var(--space-3); }
    .who { display: flex; align-items: center; gap: var(--space-3); }
    .who b { display: block; } .who small { color: var(--color-muted); font-size: .84rem; }
    .badges { margin-left: auto; display: flex; flex-wrap: wrap; gap: var(--space-2); justify-content: flex-end; }
    .avatar { display: grid; place-items: center; flex: 0 0 auto; width: 40px; height: 40px; border-radius: 50%;
      font-weight: 800; font-size: .88rem; background: var(--color-lavender); }
    .avatar.lime { background: var(--color-lime); } .avatar.peach { background: var(--color-peach); }
    .avatar.small { width: 30px; height: 30px; font-size: .72rem; }
    .avatar.ink { color: white; background: var(--color-ink); }
    h3 { margin: 0; font-size: 1.3rem; letter-spacing: -.035em; line-height: 1.3; }
    h3 a:hover { color: var(--color-primary); }
    /* Toute la carte est cliquable grâce au lien du titre. */
    .stretched::after { content: ''; position: absolute; inset: 0; border-radius: var(--radius-card); }
    .excerpt { margin: 0; line-height: 1.6; display: -webkit-box; -webkit-line-clamp: 3; -webkit-box-orient: vertical; overflow: hidden; }
    .linked { margin: 0; padding: 10px 14px; border-radius: var(--radius-button); background: var(--color-peach); font-size: .88rem; font-weight: 650; }
    .best { display: grid; gap: var(--space-2); padding: 14px 16px; border-radius: 16px; background: var(--color-lime); }
    .best-head { display: flex; flex-wrap: wrap; align-items: center; gap: var(--space-2); font-size: .9rem; }
    .best .expert { background: white; }
    .best-label { color: var(--color-ink); opacity: .7; font-size: .82rem; font-weight: 700; }
    .best p { margin: 0; font-size: .92rem; line-height: 1.55; display: -webkit-box; -webkit-line-clamp: 3; -webkit-box-orient: vertical; overflow: hidden; }
    .actions { display: flex; justify-content: space-between; gap: var(--space-3); padding-top: var(--space-3);
      border-top: 1px solid var(--color-border); color: var(--color-muted); font-size: .9rem; font-weight: 700; }
    .open { color: var(--color-primary); }
  `,
})
export class ForumPost {
  readonly topic = input.required<Topic>();
  private readonly names = inject(ForumNames);

  readonly author = computed(() => this.names.of(this.topic().authorName, this.topic().authorId));
  readonly authorInitials = computed(() => initials(this.author()));
  readonly tone = computed(() => avatarTone(this.topic().authorId));
  readonly skill = computed(() => skillLabel(this.topic()));
  readonly ago = computed(() => timeAgo(this.topic().createdAt));
  readonly bestAuthor = computed(() => {
    const best = this.topic().acceptedAnswer;
    return best ? this.names.of(best.authorName, best.authorId) : '';
  });
  readonly bestInitials = computed(() => initials(this.bestAuthor()));
}
