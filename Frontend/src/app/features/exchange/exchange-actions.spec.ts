import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { availableActions } from './exchange-actions';
import { ExchangePage } from './exchange-page';
import { Exchange, ExchangeStatus, SessionStatus, TrainingSession } from './exchange.models';

const exchange = (status: ExchangeStatus, sent: boolean): Exchange => ({
  id: 1, skillId: 7, status, createdAt: '2026-01-01T10:00:00', completedAt: null,
  requesterKeycloakId: sent ? 'me' : 'other', receiverKeycloakId: sent ? 'other' : 'me',
});
const session = (status: SessionStatus): TrainingSession => ({
  id: 5, exchangeId: 1, scheduledAt: '2999-03-04T14:30:00', durationMinutes: 60, meetingLink: null, status,
  requesterConfirmed: false, receiverConfirmed: false, completedAt: null,
});

describe('availableActions', () => {
  it('propose Accepter et Refuser pour une demande reçue, Annuler pour une demande envoyée', () => {
    expect(availableActions(exchange('PENDING', false), 'received', undefined)).toEqual(['accept', 'reject']);
    expect(availableActions(exchange('PENDING', true), 'sent', undefined)).toEqual(['cancel']);
  });
  it('permet aux deux participants d’annuler un échange accepté dont aucune séance n’a commencé', () => {
    for (const direction of ['received', 'sent'] as const) {
      const actions = (sessions: TrainingSession[]) => availableActions(exchange('ACCEPTED', direction === 'sent'), direction, sessions);
      expect(actions([])).toEqual(['cancel']);
      expect(actions([session('SCHEDULED')])).toEqual(['cancel']);
      for (const status of ['IN_PROGRESS', 'AWAITING_CONFIRMATION', 'COMPLETED'] as const) {
        expect(actions([session(status)])).toEqual([]);
      }
    }
  });
  it('ne propose rien si les séances ne sont pas vérifiées ou si l’utilisateur est inconnu', () => {
    expect(availableActions(exchange('ACCEPTED', true), 'sent', undefined)).toEqual([]);
    expect(availableActions(exchange('ACCEPTED', true), 'sent', null)).toEqual([]);
    expect(availableActions(exchange('PENDING', true), null, [])).toEqual([]);
  });
  it('ne propose rien pour les statuts finaux', () => {
    for (const status of ['COMPLETED', 'REJECTED', 'CANCELLED'] as const) {
      expect(availableActions(exchange(status, true), 'sent', [])).toEqual([]);
      expect(availableActions(exchange(status, false), 'received', [])).toEqual([]);
    }
  });
});

describe('Actions de la page Mes échanges', () => {
  let fixture: ComponentFixture<ExchangePage>;
  let http: HttpTestingController;
  const page = () => fixture.nativeElement as HTMLElement;
  const text = (selector: string) => page().querySelector(selector)?.textContent?.replace(/\s+/g, ' ').trim() ?? '';
  const buttons = () => [...page().querySelectorAll<HTMLButtonElement>('app-exchange-actions button')];
  const labels = () => buttons().map(button => button.textContent!.trim());
  const click = (label: string) => {
    buttons().find(button => button.textContent!.trim() === label)!.click();
    fixture.detectChanges();
  };

  /** Répond aux lectures de la page ; `sessions` n'est demandé que pour un échange accepté. */
  const respond = (current: Exchange, sessions: TrainingSession[] = []) => {
    http.expectOne('/api/exchanges/statistics/my').flush({
      totalExchanges: 1, pending: +(current.status === 'PENDING'), accepted: +(current.status === 'ACCEPTED'),
      rejected: 0, cancelled: 0, completed: 0, completionRate: 0,
    });
    http.expectOne('/api/exchanges/partners').flush([]);
    http.expectOne('/api/exchanges/my').flush([current]);
    if (current.status === 'ACCEPTED') http.expectOne('/api/training-sessions/exchange/1').flush(sessions);
    fixture.detectChanges();
  };
  const open = (current: Exchange, sessions?: TrainingSession[]) => {
    respond(current, sessions);
    http.expectOne('/api/skills/7').flush({ id: 7, name: 'Photographie', description: null, categoryName: null });
    fixture.detectChanges();
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [ExchangePage],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: AuthService, useValue: { user: signal({ id: 'me' }) } }],
    });
    fixture = TestBed.createComponent(ExchangePage);
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
  });
  afterEach(() => http.verify());

  it('accepte après confirmation, bloque le double clic, puis actualise tout', () => {
    open(exchange('PENDING', false));
    [...page().querySelectorAll('button')].find(button => button.textContent!.trim() === 'Voir les détails')!.click();
    fixture.detectChanges();
    http.expectOne('/api/exchanges/1').flush(exchange('PENDING', false));
    http.expectOne('/api/training-sessions/exchange/1').flush([]);
    fixture.detectChanges();

    expect(labels()).toEqual(['Accepter', 'Refuser']);
    expect(buttons().map(button => button.classList.contains('button-primary'))).toEqual([true, false]);
    click('Accepter');
    http.expectNone('/api/exchanges/1/accept');

    const confirm = buttons()[0];
    confirm.click();
    confirm.click();
    fixture.detectChanges();
    expect(buttons().every(button => button.disabled)).toBe(true);
    const request = http.expectOne('/api/exchanges/1/accept');
    expect(request.request.method).toBe('PATCH');
    request.flush(exchange('ACCEPTED', false));
    fixture.detectChanges();
    expect(text('.notice')).toContain('Demande acceptée.');

    http.expectOne('/api/exchanges/1').flush(exchange('ACCEPTED', false));
    const sessionReads = http.match('/api/training-sessions/exchange/1');
    expect(sessionReads.length).toBe(1);
    sessionReads[0].flush([]);
    respond(exchange('ACCEPTED', false), [session('SCHEDULED')]);
    expect(text('.badge')).toBe('Accepté');
    expect(text('.statistics')).toMatch(/Acceptés ?1/);
    expect(text('app-exchange-details')).toContain('Accepté');
    expect(text('.next')).toContain('4 mars 2999');
    expect(labels()).toEqual(["Annuler l'échange"]);
  });

  it('n’envoie rien si l’utilisateur revient en arrière', () => {
    open(exchange('PENDING', false));
    click('Accepter');
    expect(page().querySelector('.destructive')).toBeNull();
    click('Retour');
    click('Refuser');
    expect(text('.destructive')).toContain('Ce choix est définitif.');
    click('Retour');
    expect(labels()).toEqual(['Accepter', 'Refuser']);
  });

  it('refuse une demande reçue et annule une demande envoyée', () => {
    open(exchange('PENDING', false));
    click('Refuser');
    click('Oui, refuser');
    http.expectOne('/api/exchanges/1/reject').flush(exchange('REJECTED', false));
    respond(exchange('PENDING', true));
    click("Annuler l'échange");
    click("Oui, annuler l'échange");
    http.expectOne('/api/exchanges/1/cancel').flush(exchange('CANCELLED', true));
    respond(exchange('CANCELLED', true));
    expect(text('.notice')).toContain('Échange annulé.');
    expect(buttons()).toEqual([]);
  });

  it('revérifie les séances avant d’annuler un échange accepté', () => {
    open(exchange('ACCEPTED', true), [session('SCHEDULED')]);
    click("Annuler l'échange");
    click("Oui, annuler l'échange");
    http.expectNone('/api/exchanges/1/cancel');
    http.expectOne('/api/training-sessions/exchange/1').flush([session('IN_PROGRESS')]);
    http.expectNone('/api/exchanges/1/cancel');
    respond(exchange('ACCEPTED', true), [session('IN_PROGRESS')]);
    expect(text('.notice')).toContain('Une séance a déjà commencé');
    expect(buttons()).toEqual([]);
  });

  it('annule un échange accepté dont la séance n’a pas commencé', () => {
    open(exchange('ACCEPTED', false), [session('SCHEDULED')]);
    click("Annuler l'échange");
    click("Oui, annuler l'échange");
    http.expectOne('/api/training-sessions/exchange/1').flush([session('SCHEDULED')]);
    http.expectOne('/api/exchanges/1/cancel').flush(exchange('CANCELLED', false));
    respond(exchange('CANCELLED', false));
    expect(text('.next')).toContain("Aucune séance n'est programmée");
  });

  const failures: { status: number; body: unknown; expected: string; refreshed: boolean }[] = [
    { status: 402, body: {}, expected: "L'apprenant n'a pas assez de crédits", refreshed: false },
    { status: 403, body: {}, expected: "Tu n'es pas autorisé", refreshed: true },
    { status: 409, body: {}, expected: 'le statut de cet échange ne le permet plus', refreshed: true },
    { status: 409, body: { error: 'Seule une demande en attente peut être acceptée' }, expected: 'Seule une demande en attente', refreshed: true },
    { status: 503, body: {}, expected: 'temporairement indisponible', refreshed: false },
  ];
  for (const { status, body, expected, refreshed } of failures) {
    it(`explique l'erreur ${status} (« ${expected} ») et réactive les boutons`, () => {
      open(exchange('PENDING', false));
      click('Accepter');
      click('Oui, accepter');
      http.expectOne('/api/exchanges/1/accept').flush(body as object, { status, statusText: 'KO' });
      fixture.detectChanges();
      if (refreshed) respond(exchange('PENDING', false));
      expect(text('.notice[role=alert]')).toContain(expected);
      expect(labels()).toEqual(['Accepter', 'Refuser']);
      expect(buttons().some(button => button.disabled)).toBe(false);
    });
  }
});
