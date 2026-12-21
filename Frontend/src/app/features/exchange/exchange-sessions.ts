import { Component, DestroyRef, ElementRef, computed, effect, inject, input, linkedSignal, output, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AbstractControl, FormControl, FormGroup, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { Observable, finalize, interval } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import {
  Exchange, SESSION_STATUS, SessionAction, TrainingSession,
  calendarParts, directionOf, formatDateTime, formatDuration, hasConfirmed, nextSessionAction,
} from './exchange.models';
import { ExchangeService, sessionFailure } from './exchange.service';

const DEFAULT_DURATION = 60;
/** Fréquence de vérification de l'heure de début, en millisecondes. */
const CLOCK_INTERVAL = 5_000;

const STEPS: Record<SessionAction, { label: string; question: string; effect: string; confirm: string }> = {
  start: {
    label: 'Démarrer la séance',
    question: 'Démarrer la séance maintenant ?',
    effect: "Elle ne pourra plus être reprogrammée et l'échange ne pourra plus être annulé.",
    confirm: 'Oui, démarrer',
  },
  finish: {
    label: 'Terminer la séance',
    question: 'Terminer la séance ?',
    effect: 'Chaque participant devra ensuite confirmer qu’elle a bien eu lieu.',
    confirm: 'Oui, terminer',
  },
  confirm: {
    label: 'Confirmer la séance',
    question: 'Confirmer que la séance a bien eu lieu ?',
    effect: "Ce choix est définitif. Une fois les deux confirmations reçues, l'échange est terminé et les crédits sont versés au formateur.",
    confirm: 'Oui, confirmer',
  },
};

/** LocalDateTime Java : l'heure saisie est envoyée telle quelle, sans conversion de fuseau. */
export function toLocalDateTime(date: string, time: string): string {
  return `${date}T${time.slice(0, 5)}:00`;
}

/** Date du jour au format d'un champ `date`, dans le fuseau de l'utilisateur. */
export function localToday(now = new Date()): string {
  const pad = (value: number) => String(value).padStart(2, '0');
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`;
}

function futureDate(group: AbstractControl): ValidationErrors | null {
  const { date, time } = group.value as { date: string; time: string };
  if (!date || !time) return null;
  // Sans suffixe de fuseau, la date est lue en heure locale.
  return new Date(toLocalDateTime(date, time)) > new Date() ? null : { past: true };
}

/** Séance d'un échange : programmation, visioconférence, déroulement et double confirmation. */
@Component({
  selector: 'app-exchange-sessions',
  imports: [ReactiveFormsModule],
  templateUrl: './exchange-sessions.html',
  styleUrl: './exchange-sessions.scss',
})
export class ExchangeSessions {
  private readonly api = inject(ExchangeService);
  private readonly auth = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);

  readonly exchange = input.required<Exchange>();
  readonly sessions = input.required<readonly TrainingSession[]>();
  readonly refreshing = input(false);

  /** Séance renvoyée par le backend après une programmation, une reprogrammation ou la création du lien. */
  readonly saved = output<TrainingSession>();
  /** Relecture demandée par l'utilisateur, ou affichage peut-être périmé après une erreur. */
  readonly outdated = output<void>();

  readonly accepted = computed(() => this.exchange().status === 'ACCEPTED');
  /** Le backend n'accepte qu'une séance par échange. */
  readonly canSchedule = computed(() => this.accepted() && this.sessions().length === 0);
  readonly editable = computed(() => (this.accepted() && this.sessions().find(session => session.status === 'SCHEDULED')) || null);

  /** Se referme si la séance concernée change, par exemple si l'autre participant vient d'en programmer une. */
  readonly formOpen = linkedSignal({ source: () => this.editable()?.id, computation: () => false });
  readonly direction = computed(() => directionOf(this.exchange(), this.auth.user()?.id));
  private readonly now = signal(new Date());
  /** Séance en cours de vie et prochaine étape possible pour l'utilisateur. */
  readonly active = computed(() => {
    const session = this.accepted() ? this.sessions().find(({ status }) => status !== 'COMPLETED' && status !== 'CANCELLED') : null;
    return session ? { session, action: nextSessionAction(session, this.direction(), this.now()) } : null;
  });
  /** Confirmation affichée ; se referme si l'autre participant fait avancer la séance. */
  readonly asking = linkedSignal({ source: () => this.active()?.action, computation: () => false });

  readonly running = signal(false);
  readonly notice = signal<{ readonly success: boolean; readonly message: string } | null>(null);
  readonly minDate = signal(localToday());

  readonly form = new FormGroup({
    date: new FormControl('', { nonNullable: true, validators: Validators.required }),
    time: new FormControl('', { nonNullable: true, validators: Validators.required }),
    duration: new FormControl<number | null>(DEFAULT_DURATION, [Validators.required, Validators.min(1), Validators.pattern(/^\d+$/)]),
  }, { validators: futureDate });

  readonly steps = STEPS;
  readonly statuses = SESSION_STATUS;
  readonly calendarParts = calendarParts;
  readonly formatDateTime = formatDateTime;
  readonly formatDuration = formatDuration;

  private readonly dateInput = viewChild<ElementRef<HTMLElement>>('dateInput');
  private readonly question = viewChild<ElementRef<HTMLElement>>('question');
  private readonly successNotice = viewChild<ElementRef<HTMLElement>>('successNotice');

  constructor() {
    effect(() => this.dateInput()?.nativeElement.focus());
    // Le formulaire ou le bouton utilisé vient de disparaître : le focus passe au message.
    effect(() => this.successNotice()?.nativeElement.focus());
    effect(() => this.question()?.nativeElement.focus());
    interval(CLOCK_INTERVAL).pipe(takeUntilDestroyed()).subscribe(() => this.now.set(new Date()));
  }

  openForm(): void {
    const session = this.editable();
    this.form.reset({
      date: session?.scheduledAt.slice(0, 10) ?? '',
      time: session?.scheduledAt.slice(11, 16) ?? '',
      duration: session?.durationMinutes ?? DEFAULT_DURATION,
    });
    this.minDate.set(localToday());
    this.notice.set(null);
    this.formOpen.set(true);
  }

  showError(name: 'date' | 'time' | 'duration'): boolean {
    const control = this.form.controls[name];
    return control.touched && control.invalid;
  }
  showPastError(): boolean {
    return this.form.hasError('past') && this.form.controls.date.touched && this.form.controls.time.touched;
  }

  submit(): void {
    // Du temps a pu passer depuis la saisie : la date est revérifiée maintenant.
    this.form.updateValueAndValidity();
    this.form.markAllAsTouched();
    const { date, time, duration } = this.form.getRawValue();
    if (this.form.invalid || duration === null) return;

    const session = this.editable();
    const slot = { scheduledAt: toLocalDateTime(date, time), durationMinutes: Number(duration) };
    if (session) {
      this.run(this.api.rescheduleSession(session.id, slot), 'Séance reprogrammée.');
    } else if (this.canSchedule()) {
      this.run(this.api.scheduleSession(this.exchange().id, slot), 'Séance programmée.');
    }
  }

  createMeetingLink(): void {
    const session = this.editable();
    if (session && !session.meetingLink) this.run(this.api.createMeetingLink(session.id), 'Lien de visioconférence créé.');
  }

  ask(): void {
    this.notice.set(null);
    this.asking.set(true);
  }

  advance(): void {
    const active = this.active();
    if (!active?.action) return;
    const { session, action } = active;
    this.run(this.api.advanceSession(action, session.id), updated => {
      if (action === 'start') return 'La séance a démarré.';
      if (action === 'finish') return 'Séance terminée. Confirme maintenant qu’elle a bien eu lieu.';
      return updated.status === 'COMPLETED' ? "Les deux participants ont confirmé : l'échange est terminé." : 'Ta confirmation est enregistrée.';
    });
  }

  /** Confirmations affichées séparément : le demandeur est l'apprenant, le destinataire le formateur. */
  confirmations(session: TrainingSession) {
    return [
      { role: 'Apprenant', mine: this.direction() === 'sent', done: hasConfirmed(session, 'sent') },
      { role: 'Formateur', mine: this.direction() === 'received', done: hasConfirmed(session, 'received') },
    ];
  }

  private run(request: Observable<TrainingSession>, success: string | ((session: TrainingSession) => string)): void {
    // `running` change avant l'envoi : un double clic ne peut pas lancer deux requêtes.
    if (this.running()) return;
    this.running.set(true);
    this.notice.set(null);
    request.pipe(
      finalize(() => {
        this.running.set(false);
        this.asking.set(false);
      }),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe({
      next: session => {
        this.formOpen.set(false);
        this.notice.set({ success: true, message: typeof success === 'string' ? success : success(session) });
        this.saved.emit(session);
      },
      error: error => {
        // Le formulaire reste ouvert avec la saisie, pour pouvoir choisir un autre créneau.
        const { message, outdated } = sessionFailure(error);
        this.notice.set({ success: false, message });
        if (outdated) this.outdated.emit();
      },
    });
  }
}
