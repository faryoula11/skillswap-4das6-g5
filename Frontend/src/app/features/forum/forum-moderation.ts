import { Component, DestroyRef, inject, output, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { ForumReport, Loadable, timeAgo } from './forum.models';
import { ForumService, errorMessage } from './forum.service';

/**
 * Modération (administrateurs) : les signalements en attente, avec deux décisions possibles :
 * supprimer le contenu signalé, ou ignorer le signalement.
 */
@Component({
  selector: 'app-forum-moderation',
  imports: [RouterLink],
  template: `
    @switch (reports().state) {
      @case ('ready') {
        @let list = readyList();
        <section class="card moderation" aria-labelledby="moderation-title">
          <button type="button" class="head" [attr.aria-expanded]="open()" (click)="open.set(!open())">
            <h2 id="moderation-title">Signalements à traiter</h2>
            <span class="badge" [class.badge-warning]="list.length > 0" [class.badge-success]="list.length === 0">{{ list.length }}</span>
            <span class="chevron" aria-hidden="true">{{ open() ? '▴' : '▾' }}</span>
          </button>
          @if (open()) {
            @if (message(); as m) { <p class="field-error" role="alert">{{ m }}</p> }
            @if (list.length === 0) {
              <p class="empty">Aucun signalement en attente.</p>
            } @else {
              <ul>
                @for (r of list; track r.id) {
                  <li>
                    <div class="what">
                      <span class="badge badge-info">{{ r.targetType === 'TOPIC' ? 'Sujet' : 'Réponse' }}</span>
                      <p>« {{ r.reason }} »</p>
                      <small>Signalé {{ ago(r.createdAt) }}</small>
                    </div>
                    <div class="actions">
                      @if (r.topicId) { <a class="button button-secondary" [routerLink]="['/forum', r.topicId]">Voir</a> }
                      <button type="button" class="button button-secondary" [disabled]="busy()" (click)="decide(r, false)">Ignorer</button>
                      <button type="button" class="button button-dark" [disabled]="busy()" (click)="decide(r, true)">Supprimer le contenu</button>
                    </div>
                  </li>
                }
              </ul>
            }
          }
        </section>
      }
      @case ('error') {
        <section class="card moderation"><p class="field-error" role="alert">{{ errorText() }}</p></section>
      }
    }
  `,
  styles: `
    :host { display: block; width: min(100%, 860px); margin: 0 auto var(--space-4); }
    .moderation { padding: var(--space-4) var(--space-5); border-left: 4px solid var(--color-primary); }
    .head { all: unset; cursor: pointer; display: flex; align-items: center; gap: var(--space-3); width: 100%; }
    .head h2 { margin: 0; font-size: 1.05rem; }
    .chevron { margin-left: auto; color: var(--color-muted); }
    ul { list-style: none; margin: var(--space-3) 0 0; padding: 0; display: grid; gap: var(--space-3); }
    li { display: flex; gap: var(--space-3); align-items: center; justify-content: space-between; flex-wrap: wrap;
      padding-top: var(--space-3); border-top: 1px solid var(--color-border); }
    .what p { margin: 6px 0 2px; font-weight: 650; }
    .what small, .empty { color: var(--color-muted); }
    .actions { display: flex; gap: var(--space-2); flex-wrap: wrap; }
  `,
})
export class ForumModeration {
  private readonly api = inject(ForumService);
  private readonly destroyRef = inject(DestroyRef);

  /** Prévient la page quand un contenu a été supprimé (pour recharger le fil). */
  readonly contentRemoved = output<void>();

  readonly reports = signal<Loadable<readonly ForumReport[]>>({ state: 'loading' });
  readonly open = signal(true);
  readonly busy = signal(false);
  readonly message = signal('');
  readonly ago = timeAgo;

  constructor() {
    this.load();
  }

  readyList(): readonly ForumReport[] {
    const r = this.reports();
    return r.state === 'ready' ? r.value : [];
  }

  errorText(): string {
    const r = this.reports();
    return r.state === 'error' ? r.message : '';
  }

  load(): void {
    this.api.getPendingReports().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: page => this.reports.set({ state: 'ready', value: page.content }),
      error: err => this.reports.set({ state: 'error', message: errorMessage(err, 'Impossible de charger les signalements.') }),
    });
  }

  decide(report: ForumReport, remove: boolean): void {
    this.busy.set(true);
    this.message.set('');
    this.api.decideReport(report.id, remove, remove).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.busy.set(false);
        this.reports.set({ state: 'ready', value: this.readyList().filter(r => r.id !== report.id) });
        if (remove) this.contentRemoved.emit();
      },
      error: err => {
        this.busy.set(false);
        this.message.set(errorMessage(err, 'Impossible de traiter ce signalement.'));
      },
    });
  }
}
