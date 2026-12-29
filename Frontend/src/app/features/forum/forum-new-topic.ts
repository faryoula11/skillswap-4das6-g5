import { Component, DestroyRef, ElementRef, computed, inject, input, output, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ExchangeOption, SkillOption, Topic } from './forum.models';
import { ForumService, errorMessage } from './forum.service';

/** Formulaire « Nouvelle question », ouvert depuis la zone « Quelle est ta question ? ». */
@Component({
  selector: 'app-forum-new-topic',
  imports: [ReactiveFormsModule],
  template: `
    <form class="card form" [formGroup]="form" (ngSubmit)="submit()" aria-labelledby="new-topic-title">
      <div class="head">
        <h2 id="new-topic-title" class="section-title">Nouvelle question</h2>
        <button type="button" class="close" aria-label="Fermer" (click)="closed.emit()">×</button>
      </div>

      <div class="grid">
        <div class="field">
          <label class="field-label" for="topic-title">Titre</label>
          <input #titleInput id="topic-title" class="input" formControlName="title" maxlength="150"
            placeholder="Ex. Comment débuter en Java quand on vient de Python ?"
            [attr.aria-invalid]="invalid('title') || null" aria-describedby="topic-title-error">
          @if (invalid('title')) { <p class="field-error" id="topic-title-error">Le titre doit faire entre 5 et 150 caractères.</p> }
        </div>
        <div class="field">
          <label class="field-label" for="topic-skill">Compétence</label>
          <select id="topic-skill" class="input" formControlName="skillId" (change)="exchangeId.set(null)"
            [attr.aria-invalid]="invalid('skillId') || null">
            <option [ngValue]="null" disabled>{{ skillsState() === 'loading' ? 'Chargement…' : 'Choisir une compétence' }}</option>
            @for (skill of options(); track skill.id) { <option [ngValue]="skill.id">{{ skill.name }}</option> }
          </select>
          @if (skillsState() === 'error') {
            <p class="field-error">La liste des compétences n'a pas pu être chargée.
              <button type="button" class="retry" (click)="loadSkills()">Réessayer</button></p>
          } @else if (skillsState() === 'ready' && options().length === 0) {
            <p class="field-error">Aucune compétence dans le catalogue de skill-service.</p>
          } @else if (invalid('skillId')) { <p class="field-error">Choisis la compétence concernée.</p> }
        </div>
      </div>

      <div class="field">
        <label class="field-label" for="topic-content">Ta question</label>
        <textarea id="topic-content" class="input" formControlName="content" maxlength="5000"
          placeholder="Explique ce que tu as essayé et où tu bloques…" [attr.aria-invalid]="invalid('content') || null"></textarea>
        @if (invalid('content')) { <p class="field-error">Ta question doit faire au moins 10 caractères.</p> }
      </div>

      @if (exchangesForSkill().length > 0) {
        <div class="field">
          <label class="field-label" for="topic-exchange">Lier à un de mes échanges (facultatif)</label>
          <select id="topic-exchange" class="input" [value]="exchangeId() ?? ''" (change)="selectExchange($event)">
            <option value="">Aucun échange</option>
            @for (exchange of exchangesForSkill(); track exchange.id) {
              <option [value]="exchange.id">Échange n° {{ exchange.id }} · {{ exchange.status }}</option>
            }
          </select>
          <p class="field-hint">Pratique pour poser une question après une séance : le forum vérifie que tu fais partie de l'échange.</p>
        </div>
      }

      @if (error()) { <p class="field-error" role="alert">{{ error() }}</p> }

      <div class="buttons">
        <button type="button" class="button button-secondary" (click)="closed.emit()">Annuler</button>
        <button type="submit" class="button button-primary" [attr.aria-disabled]="sending() || null">
          {{ sending() ? 'Publication…' : 'Publier ma question' }}
        </button>
      </div>
    </form>
  `,
  styles: `
    .form { display: grid; gap: var(--space-4); }
    .head { display: flex; justify-content: space-between; align-items: center; }
    .close { width: 40px; height: 40px; border-radius: 50%; border: 1px solid var(--color-border); background: white; font-size: 1.4rem; cursor: pointer; }
    .grid { display: grid; grid-template-columns: minmax(0, 1.6fr) minmax(0, 1fr); gap: var(--space-4); }
    .buttons { display: flex; justify-content: flex-end; gap: var(--space-3); }
    .retry { margin-left: 6px; padding: 0; border: 0; background: none; color: var(--color-primary); font-weight: 700; text-decoration: underline; cursor: pointer; }
    @media (max-width: 720px) { .grid { grid-template-columns: 1fr; } }
  `,
})
export class ForumNewTopic {
  private readonly api = inject(ForumService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly titleInput = viewChild<ElementRef<HTMLInputElement>>('titleInput');

  readonly skills = input.required<readonly SkillOption[]>();
  readonly initialSkillId = input<number | null>(null);
  readonly created = output<Topic>();
  readonly closed = output<void>();

  readonly form = inject(FormBuilder).nonNullable.group({
    title: ['', [Validators.required, Validators.minLength(5), Validators.maxLength(150)]],
    content: ['', [Validators.required, Validators.minLength(10), Validators.maxLength(5000)]],
    skillId: [null as number | null, Validators.required],
  });

  /** Liste rechargée à chaque ouverture du formulaire (skill-service peut avoir démarré entre-temps). */
  readonly fetched = signal<readonly SkillOption[]>([]);
  readonly skillsState = signal<'loading' | 'ready' | 'error'>('loading');
  readonly options = computed(() => (this.fetched().length ? this.fetched() : this.skills()));

  readonly sending = signal(false);
  readonly error = signal('');
  readonly exchanges = signal<readonly ExchangeOption[]>([]);
  readonly exchangeId = signal<number | null>(null);
  private readonly skillId = signal<number | null>(null);
  readonly exchangesForSkill = computed(() =>
    this.exchanges().filter(e => e.skillId === this.skillId() && (e.status === 'ACCEPTED' || e.status === 'COMPLETED')));

  constructor() {
    this.form.controls.skillId.valueChanges.pipe(takeUntilDestroyed()).subscribe(id => this.skillId.set(id));
    this.loadSkills();
    // Les échanges servent seulement à proposer un lien : en cas d'erreur, le champ reste caché.
    this.api.getMyExchanges().pipe(takeUntilDestroyed()).subscribe({ next: list => this.exchanges.set(list), error: () => {} });
    queueMicrotask(() => {
      if (this.initialSkillId()) this.form.controls.skillId.setValue(this.initialSkillId());
      this.titleInput()?.nativeElement.focus();
    });
  }

  loadSkills(): void {
    this.skillsState.set('loading');
    this.api.getSkills().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: list => { this.fetched.set(list); this.skillsState.set('ready'); },
      error: () => this.skillsState.set(this.skills().length ? 'ready' : 'error'),
    });
  }

  invalid(name: 'title' | 'content' | 'skillId'): boolean {
    const control = this.form.controls[name];
    return control.invalid && (control.touched || control.dirty);
  }

  selectExchange(event: Event): void {
    const value = (event.target as HTMLSelectElement).value;
    this.exchangeId.set(value ? Number(value) : null);
  }

  submit(): void {
    if (this.sending()) return;
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const { title, content, skillId } = this.form.getRawValue();
    this.sending.set(true);
    this.error.set('');
    this.api
      .createTopic({ title: title.trim(), content: content.trim(), skillId: skillId!, exchangeId: this.exchangeId() })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: topic => {
          this.sending.set(false);
          this.created.emit(topic);
        },
        error: error => {
          this.sending.set(false);
          this.error.set(errorMessage(error, "Ta question n'a pas pu être publiée. Réessaie."));
        },
      });
  }
}
