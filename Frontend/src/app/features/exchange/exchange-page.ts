import { Location } from '@angular/common';
import { Component, DestroyRef, ElementRef, computed, effect, inject, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { Observable, Subscription, catchError, finalize, forkJoin, map, of, switchMap, throwError } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { ExchangeActions, availableActions, canCancelSessions } from './exchange-actions';
import { downloadSessionIcs } from './exchange-agenda';
import { ExchangeCard } from './exchange-card';
import { ExchangeCountdown } from './exchange-countdown';
import { ExchangeDetails } from './exchange-details';
import { ExchangeHistory } from './exchange-history';
import { ExchangeIcon, IconName } from './exchange-icon';
import { ExchangePartner } from './exchange-partner';
import { ExchangeRequest } from './exchange-request';
import { ExchangeState } from './exchange-state';
import { ExchangeWeek } from './exchange-week';
import {
  Direction, EXCHANGE_STATUS, Exchange, ExchangeAction, ExchangeStatistics, ExchangeStatus, Loadable, PREPARED_REQUEST, PartnerName, Skill,
  SkillOffer, TrainingSession, directionOf, formatDateTime, formatDuration, isRequestable, nextSession, partnerOf, preparedRequestFrom, skillLabel,
} from './exchange.models';
import { ExchangeService, SessionStartedError, actionFailure, errorMessage } from './exchange.service';

type View = 'requests' | 'history';

const SUCCESS: Record<ExchangeAction, string> = {
  accept: 'Demande acceptée.',
  reject: 'Demande refusée.',
  cancel: 'Échange annulé.',
};

interface UpcomingSession {
  /** Séances lues ; la prochaine est choisie à chaque seconde, sans rechargement. */
  readonly sessions: readonly TrainingSession[];
  /** Vrai si les séances d'au moins un échange n'ont pas pu être lues. */
  readonly incomplete: boolean;
}

@Component({
  selector: 'app-exchange-page',
  imports: [ExchangeActions, ExchangeCard, ExchangeCountdown, ExchangeDetails, ExchangeHistory, ExchangeIcon, ExchangePartner, ExchangeRequest, ExchangeState, ExchangeWeek, RouterLink],
  templateUrl: './exchange-page.html',
  styleUrl: './exchange-page.scss',
})
export class ExchangePage {
  private readonly api = inject(ExchangeService);
  private readonly auth = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly location = inject(Location);
  private statisticsRequest?: Subscription;
  private exchangesRequest?: Subscription;
  private sessionsRequest?: Subscription;
  private partnersRequest?: Subscription;

  readonly statistics = signal<Loadable<ExchangeStatistics>>({ state: 'loading' });
  readonly exchanges = signal<Loadable<Exchange[]>>({ state: 'loading' });
  readonly upcoming = signal<Loadable<UpcomingSession>>({ state: 'loading' });
  /** Horloge de la carte : une séance dont le créneau se termine laisse place à la suivante. */
  private readonly now = signal(new Date());
  readonly skills = signal<ReadonlyMap<number, Skill>>(new Map());
  /** Noms connus des partenaires, par identifiant Keycloak (jamais affiché). */
  readonly partners = signal<ReadonlyMap<string, PartnerName>>(new Map());
  /** Séances des échanges acceptés ; `null` si leur lecture a échoué. */
  readonly sessions = signal<ReadonlyMap<number, TrainingSession[] | null>>(new Map());

  /** Action choisie, en attente de confirmation ou en cours d'envoi. Une seule à la fois. */
  readonly choice = signal<{ readonly id: number; readonly action: ExchangeAction } | null>(null);
  readonly running = signal(false);
  readonly notice = signal<{ readonly success: boolean; readonly message: string } | null>(null);
  readonly detailsVersion = signal(0);
  private readonly noticeElement = viewChild<ElementRef<HTMLElement>>('noticeElement');

  readonly view = signal<View>('requests');
  readonly views: readonly { value: View; label: string }[] = [
    { value: 'requests', label: 'Mes demandes' },
    { value: 'history', label: 'Historique' },
  ];

  /** Vrai pendant la création d'une demande. */
  readonly creating = signal(false);
  /** Offre vérifiée venant de « Pour toi » : le formulaire s'ouvre sur sa confirmation. */
  readonly preparedOffer = signal<SkillOffer | null>(null);
  /** Vrai pendant la vérification de cette offre auprès de skill-service. */
  readonly checkingOffer = signal(false);
  private readonly createButton = viewChild.required<ElementRef<HTMLElement>>('createButton');

  readonly direction = signal<Direction | 'all'>('all');
  readonly status = signal<ExchangeStatus | 'all'>('all');
  readonly openId = signal<number | null>(null);

  readonly directions: readonly { value: Direction | 'all'; label: string }[] = [
    { value: 'all', label: 'Tous' },
    { value: 'received', label: 'Reçus' },
    { value: 'sent', label: 'Envoyés' },
  ];
  readonly statusOptions = Object.entries(EXCHANGE_STATUS).map(([value, { label }]) => ({ value, label }));
  readonly formatDateTime = formatDateTime;
  readonly formatDuration = formatDuration;

  readonly rows = computed(() => {
    const exchanges = this.exchanges();
    const userId = this.auth.user()?.id;
    if (exchanges.state !== 'ready') return [];
    return exchanges.value.map(exchange => {
      const direction = directionOf(exchange, userId);
      return { exchange, direction, partner: partnerOf(exchange, direction, this.partners()), actions: availableActions(exchange, direction, this.sessions().get(exchange.id)) };
    });
  });
  readonly visibleRows = computed(() => this.rows().filter(({ exchange, direction }) =>
    (this.direction() === 'all' || direction === this.direction()) &&
    (this.status() === 'all' || exchange.status === this.status())));

  readonly statisticCards = computed<{ label: string; icon: IconName; tone: string; value?: number }[]>(() => {
    const statistics = this.statistics();
    const value = statistics.state === 'ready' ? statistics.value : null;
    return [
      { label: 'En attente', icon: 'clock', tone: 'peach', value: value?.pending },
      { label: 'Acceptés', icon: 'check', tone: 'card-lime', value: value?.accepted },
      { label: 'Terminés', icon: 'award', tone: 'card-lavender', value: value?.completed },
    ];
  });
  readonly upcomingRow = computed(() => {
    const upcoming = this.upcoming();
    const session = upcoming.state === 'ready' ? nextSession(upcoming.value.sessions, this.now()) : null;
    const row = session && this.rows().find(({ exchange }) => exchange.id === session.exchangeId);
    return session && row ? { session, ...row } : null;
  });

  constructor() {
    // La carte concernée peut sortir du filtre : le focus amène l'utilisateur au message.
    effect(() => this.noticeElement()?.nativeElement.focus());
    const clock = setInterval(() => this.now.set(new Date()), 1000);
    this.destroyRef.onDestroy(() => clearInterval(clock));
    this.loadStatistics();
    this.loadExchanges();
    this.openPreparedRequest();
  }

  /**
   * Demande préparée par « Pour toi » : l'offre est revérifiée avant d'ouvrir le formulaire, rien n'est envoyé.
   * L'état est retiré de l'historique dès sa lecture : ni un rafraîchissement ni un retour ne rouvrent le formulaire.
   */
  private openPreparedRequest(): void {
    const state = this.location.getState();
    if (typeof state !== 'object' || state === null || !(PREPARED_REQUEST in state)) return;
    const { [PREPARED_REQUEST]: value, ...rest } = state as Record<string, unknown>;
    this.location.replaceState(this.location.path(true), '', rest);

    const prepared = preparedRequestFrom(value);
    if (!prepared) return;
    this.checkingOffer.set(true);
    this.api.findOffer(prepared.teacherId, prepared.skillId).pipe(
      finalize(() => this.checkingOffer.set(false)),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe({
      next: offer => {
        const userId = this.auth.user()?.id;
        if (offer && isRequestable(offer, userId)) {
          this.preparedOffer.set(offer);
          this.creating.set(true);
        } else {
          this.notice.set({ success: false, message: offer?.userId === userId || prepared.teacherId === userId
            ? "C'est ta propre offre : tu ne peux pas la demander."
            : 'Ce formateur ne propose plus cette compétence.' });
        }
      },
      error: error => this.notice.set({ success: false, message: errorMessage(error) }),
    });
  }

  /** `quiet` : garde les données affichées pendant l'actualisation. */
  loadStatistics(quiet = false): void {
    this.statisticsRequest?.unsubscribe();
    if (!quiet) this.statistics.set({ state: 'loading' });
    this.statisticsRequest = this.api.getMyStatistics().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: value => this.statistics.set({ state: 'ready', value }),
      error: error => this.statistics.set({ state: 'error', message: errorMessage(error) }),
    });
  }

  loadExchanges(quiet = false): void {
    this.loadPartners();
    this.exchangesRequest?.unsubscribe();
    this.sessionsRequest?.unsubscribe();
    if (!quiet) {
      this.exchanges.set({ state: 'loading' });
      this.upcoming.set({ state: 'loading' });
    }
    this.exchangesRequest = this.api.getMine().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: exchanges => {
        // L'API ne garantit pas d'ordre : les plus récents d'abord.
        const value = [...exchanges].sort((a, b) =>
          (b.createdAt ?? '').localeCompare(a.createdAt ?? '') || b.id - a.id);
        this.exchanges.set({ state: 'ready', value });
        this.loadSkills(value);
        this.loadUpcoming(value);
      },
      error: error => {
        const message = errorMessage(error);
        this.exchanges.set({ state: 'error', message });
        this.upcoming.set({ state: 'error', message });
      },
    });
  }

  /** Un seul appel pour tous les échanges, sans les bloquer : en cas d'échec, les noms déjà connus restent. */
  private loadPartners(): void {
    this.partnersRequest?.unsubscribe();
    this.partnersRequest = this.api.getPartners().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: partners => this.partners.set(new Map(partners.map(partner => [partner.keycloakId, partner]))),
      error: () => undefined,
    });
  }

  retryAll(): void {
    this.loadStatistics();
    this.loadExchanges();
  }

  choose(id: number, action: ExchangeAction | null): void {
    if (!this.running()) this.choice.set(action && { id, action });
  }

  confirmAction(): void {
    const choice = this.choice();
    const row = this.rows().find(({ exchange }) => exchange.id === choice?.id);
    // `running` change avant l'envoi : un double clic ne peut pas lancer deux requêtes.
    if (!choice || !row?.actions.includes(choice.action) || this.running()) return;
    this.running.set(true);
    this.notice.set(null);

    this.send(row.exchange, choice.action).pipe(
      finalize(() => {
        this.running.set(false);
        this.choice.set(null);
      }),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe({
      next: updated => {
        // Le nouveau statut s'applique tout de suite, pour ne pas reproposer l'ancienne action.
        this.exchanges.update(current => current.state !== 'ready' ? current : {
          state: 'ready', value: current.value.map(exchange => (exchange.id === updated.id ? updated : exchange)),
        });
        this.notice.set({ success: true, message: SUCCESS[choice.action] });
        this.refresh();
      },
      error: error => {
        const { message, outdated } = actionFailure(error);
        this.notice.set({ success: false, message });
        if (outdated) this.refresh();
      },
    });
  }

  /** Avant d'annuler un échange accepté, les séances sont relues : l'une d'elles a pu commencer entre-temps. */
  private send(exchange: Exchange, action: ExchangeAction): Observable<Exchange> {
    const request = this.api.execute(action, exchange.id);
    if (action !== 'cancel' || exchange.status !== 'ACCEPTED') return request;
    return this.api.getSessions(exchange.id).pipe(
      switchMap(sessions => (canCancelSessions(sessions) ? request : throwError(() => new SessionStartedError()))),
    );
  }

  showView(view: View): void {
    // Un ancien message ne doit pas reprendre le focus au retour sur Mes demandes.
    if (this.view() === 'requests' && view !== 'requests') this.notice.set(null);
    this.view.set(view);
  }
  /** Flèches du clavier entre les deux onglets. */
  switchTab(event: Event): void {
    event.preventDefault();
    const view = this.view() === 'requests' ? 'history' : 'requests';
    this.showView(view);
    document.getElementById(`tab-${view}`)?.focus();
  }

  openRequest(): void {
    this.notice.set(null);
    this.preparedOffer.set(null);
    this.creating.set(true);
  }
  closeRequest(): void {
    this.creating.set(false);
    this.preparedOffer.set(null);
    this.createButton().nativeElement.focus();
  }
  requestCreated(): void {
    this.creating.set(false);
    this.preparedOffer.set(null);
    this.view.set('requests');
    // Un filtre actif pourrait masquer la nouvelle demande.
    this.resetFilters();
    this.notice.set({ success: true, message: 'Demande envoyée. Le formateur peut maintenant y répondre.' });
    this.refresh();
  }

  refresh(): void {
    this.loadStatistics(true);
    this.loadExchanges(true);
    this.detailsVersion.update(version => version + 1);
  }

  skillName(skillId: number): string {
    return skillLabel(this.skills(), skillId);
  }
  /** Fichier .ics créé dans le navigateur, à partir de la séance telle que lue dans l'API. */
  addToAgenda(session: TrainingSession, skillId: number): void {
    downloadSessionIcs(session, this.skillName(skillId));
  }
  selectStatus(event: Event): void {
    this.status.set((event.target as HTMLSelectElement).value as ExchangeStatus | 'all');
  }
  resetFilters(): void {
    this.direction.set('all');
    this.status.set('all');
  }
  toggleDetails(id: number): void {
    this.openId.update(open => (open === id ? null : id));
  }

  /** Un nom introuvable n'empêche pas d'afficher l'échange. */
  loadSkills(exchanges: readonly Exchange[]): void {
    for (const id of new Set(exchanges.map(exchange => exchange.skillId))) {
      if (this.skills().has(id)) continue;
      this.api.getSkill(id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: skill => this.skills.update(skills => new Map(skills).set(id, skill)),
        error: () => undefined,
      });
    }
  }

  /** Seul un échange accepté peut avoir une séance programmée. */
  private loadUpcoming(exchanges: readonly Exchange[]): void {
    const accepted = exchanges.filter(exchange => exchange.status === 'ACCEPTED');
    const requests = accepted.map(exchange => this.api.getSessions(exchange.id).pipe(catchError(() => of(null))));

    this.sessionsRequest = (requests.length ? forkJoin(requests) : of([])).pipe(
      map(results => ({
        byExchange: new Map(accepted.map((exchange, index) => [exchange.id, results[index]])),
        sessions: results.flatMap(sessions => sessions ?? []),
        incomplete: results.some(sessions => sessions === null),
      })),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe(({ byExchange, ...value }) => {
      this.sessions.set(byExchange);
      this.upcoming.set({ state: 'ready', value });
    });
  }
}
