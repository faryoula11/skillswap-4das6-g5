import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { vi } from 'vitest';
import { AuthService } from '../../core/auth/auth.service';
import { POLLING_INTERVAL } from './exchange-details';
import { ExchangePage } from './exchange-page';
import { Exchange, ExchangeStatus, SessionStatus, TrainingSession } from './exchange.models';
import { ExchangeSessions, localToday, toLocalDateTime } from './exchange-sessions';

const LINK = 'https://meet.jit.si/SkillSwap-0b9f';
const exchange = (status: ExchangeStatus): Exchange => ({
  id: 1, skillId: 7, status, createdAt: '2026-01-01T10:00:00', completedAt: null,
  requesterKeycloakId: 'me', receiverKeycloakId: 'other',
});
const session = (changes: Partial<TrainingSession> = {}): TrainingSession => ({
  id: 5, exchangeId: 1, scheduledAt: '2999-03-04T14:30:00', durationMinutes: 90, meetingLink: null, status: 'SCHEDULED',
  requesterConfirmed: false, receiverConfirmed: false, completedAt: null, ...changes,
});

describe('Dates des séances', () => {
  it('garde l’heure saisie, au format LocalDateTime et sans fuseau', () => {
    expect(toLocalDateTime('2026-07-01', '00:15')).toBe('2026-07-01T00:15:00');
    expect(toLocalDateTime('2026-07-01', '00:15:30')).toBe('2026-07-01T00:15:00');
  });
  it('calcule le jour courant en heure locale', () => expect(localToday(new Date(2026, 0, 5, 0, 10))).toBe('2026-01-05'));
});

describe('ExchangeSessions', () => {
  let fixture: ComponentFixture<ExchangeSessions>;
  let http: HttpTestingController;
  let saved: TrainingSession[];
  let outdated: number;
  const element = () => fixture.nativeElement as HTMLElement;
  const text = () => element().textContent!.replace(/\s+/g, ' ');
  const labels = () => [...element().querySelectorAll('button, a')].map(item => item.textContent!.trim()).filter(label => label !== 'Actualiser');
  const click = (label: string) => {
    [...element().querySelectorAll('button')].find(button => button.textContent!.trim() === label)!.click();
    fixture.detectChanges();
  };
  const fill = (type: string, value: string) => {
    const input = element().querySelector<HTMLInputElement>(`input[type=${type}]`)!;
    input.value = value;
    input.dispatchEvent(new Event('input'));
  };
  const value = (type: string) => element().querySelector<HTMLInputElement>(`input[type=${type}]`)!.value;
  const open = (status: ExchangeStatus, sessions: TrainingSession[]) => {
    fixture.componentRef.setInput('exchange', exchange(status));
    fixture.componentRef.setInput('sessions', sessions);
    fixture.detectChanges();
  };

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [ExchangeSessions], providers: [provideHttpClient(), provideHttpClientTesting(),
      { provide: AuthService, useValue: { user: signal({ id: 'me' }) } }] });
    fixture = TestBed.createComponent(ExchangeSessions);
    http = TestBed.inject(HttpTestingController);
    saved = [];
    outdated = 0;
    fixture.componentInstance.saved.subscribe(value => saved.push(value));
    fixture.componentInstance.outdated.subscribe(() => outdated++);
  });
  afterEach(() => http.verify());

  it('ne propose de programmer que pour un échange accepté sans séance', () => {
    for (const status of ['PENDING', 'COMPLETED', 'REJECTED', 'CANCELLED'] as const) {
      open(status, []);
      expect(labels()).toEqual([]);
    }
    open('ACCEPTED', []);
    expect(labels()).toEqual(['Programmer une séance']);
  });

  it('ne permet de modifier qu’une séance programmée', () => {
    for (const status of ['IN_PROGRESS', 'AWAITING_CONFIRMATION', 'COMPLETED', 'CANCELLED'] as SessionStatus[]) {
      open('ACCEPTED', [session({ status })]);
      expect(labels()).not.toContain('Reprogrammer');
      expect(labels()).not.toContain('Générer le lien Jitsi');
    }
    open('ACCEPTED', [session()]);
    expect(text()).toContain('4 mars 2999');
    expect(text()).toContain('1 h 30');
    expect(labels()).toEqual(['Générer le lien Jitsi', 'Reprogrammer']);
  });

  it('programme une séance de 60 minutes par défaut, une seule fois', () => {
    open('ACCEPTED', []);
    click('Programmer une séance');
    expect(value('number')).toBe('60');
    fill('date', '2999-07-01');
    fill('time', '00:15');
    click('Programmer la séance');
    element().querySelector('form')!.dispatchEvent(new Event('submit'));
    fixture.detectChanges();
    expect([...element().querySelectorAll('button')].every(button => button.disabled)).toBe(true);

    const { request, flush } = (call => ({ request: call.request, flush: () => call.flush(session()) }))(http.expectOne('/api/training-sessions'));
    expect(request.method).toBe('POST');
    expect(request.body).toEqual({ exchangeId: 1, scheduledAt: '2999-07-01T00:15:00', durationMinutes: 60 });
    flush();
    fixture.detectChanges();
    expect(saved).toEqual([session()]);
    expect(text()).toContain('Séance programmée.');
    expect(element().querySelector('form')).toBeNull();
  });

  it('refuse une saisie vide, une date passée et une durée invalide', () => {
    open('ACCEPTED', []);
    click('Programmer une séance');
    click('Programmer la séance');
    expect(text()).toContain('Choisis une date.');
    expect(text()).toContain('Choisis une heure.');

    fill('date', '2020-01-01');
    fill('time', '10:00');
    click('Programmer la séance');
    expect(text()).toContain('La séance doit être dans le futur.');

    fill('date', '2999-01-01');
    for (const duration of ['0', '-5', '1.5', '']) {
      fill('number', duration);
      click('Programmer la séance');
      expect(text()).toContain('Indique un nombre entier de minutes');
    }
    http.expectNone('/api/training-sessions');
  });

  it('reprogramme la séance existante à partir de ses valeurs', () => {
    open('ACCEPTED', [session()]);
    click('Reprogrammer');
    expect([value('date'), value('time'), value('number')]).toEqual(['2999-03-04', '14:30', '90']);
    fill('time', '16:00');
    click('Enregistrer la nouvelle date');
    const call = http.expectOne('/api/training-sessions/5/reschedule');
    expect(call.request.method).toBe('PATCH');
    expect(call.request.body).toEqual({ scheduledAt: '2999-03-04T16:00:00', durationMinutes: 90 });
    call.flush(session({ scheduledAt: '2999-03-04T16:00:00' }));
    expect(saved[0].scheduledAt).toBe('2999-03-04T16:00:00');
  });

  it('génère le lien une seule fois et n’affiche que celui du backend', () => {
    open('ACCEPTED', [session()]);
    const button = [...element().querySelectorAll('button')].find(item => item.textContent!.trim() === 'Générer le lien Jitsi')!;
    button.click();
    button.click();
    const call = http.expectOne('/api/training-sessions/5/meeting-link');
    expect(call.request.method).toBe('POST');
    call.flush(session({ meetingLink: LINK }));
    open('ACCEPTED', saved);
    expect(labels()).toEqual(['Ouvrir la visioconférence', 'Reprogrammer']);
    expect(element().querySelector('a')!.href).toBe(LINK);
  });

  const past = '2020-01-01T10:00:00';

  it('ne permet de démarrer qu’avec un lien et une fois l’heure atteinte', () => {
    open('ACCEPTED', [session({ scheduledAt: past })]);
    expect(labels()).not.toContain('Démarrer la séance');
    expect(text()).toContain('Génère le lien Jitsi pour pouvoir démarrer');
    open('ACCEPTED', [session({ meetingLink: LINK })]);
    expect(labels()).not.toContain('Démarrer la séance');
    expect(text()).toContain("pourra démarrer à l'heure prévue");
    open('ACCEPTED', [session({ scheduledAt: past, meetingLink: LINK })]);
    expect(labels()).toContain('Démarrer la séance');
  });

  it('démarre après confirmation, une seule fois', () => {
    open('ACCEPTED', [session({ scheduledAt: past, meetingLink: LINK })]);
    click('Démarrer la séance');
    click('Retour');
    click('Démarrer la séance');
    const confirm = [...element().querySelectorAll('button')].find(button => button.textContent!.trim() === 'Oui, démarrer')!;
    confirm.click();
    confirm.click();
    fixture.detectChanges();
    expect(confirm.disabled).toBe(true);
    const call = http.expectOne('/api/training-sessions/5/start');
    expect(call.request.method).toBe('PATCH');
    call.flush(session({ scheduledAt: past, meetingLink: LINK, status: 'IN_PROGRESS' }));
    open('ACCEPTED', saved);
    expect(text()).toContain('La séance a démarré.');
    expect(labels()).toEqual(['Ouvrir la visioconférence', 'Terminer la séance']);
    const link = element().querySelector('a')!;
    expect([link.href, link.target, link.rel]).toEqual([LINK, '_blank', 'noopener noreferrer']);
  });

  it('termine une séance en cours', () => {
    open('ACCEPTED', [session({ status: 'IN_PROGRESS', meetingLink: LINK })]);
    click('Terminer la séance');
    click('Oui, terminer');
    http.expectOne('/api/training-sessions/5/finish').flush(session({ status: 'AWAITING_CONFIRMATION' }));
    open('ACCEPTED', saved);
    expect(labels()).toEqual(['Confirmer la séance']);
  });

  const confirmations = () => [...element().querySelectorAll('.confirmations li')].map(item => item.textContent!.replace(/\s+/g, ' ').trim());

  it('confirme une seule fois puis attend l’autre participant', () => {
    open('ACCEPTED', [session({ status: 'AWAITING_CONFIRMATION' })]);
    expect(confirmations()).toEqual([expect.stringMatching(/^Apprenant \(toi\) ?En attente$/), expect.stringMatching(/^Formateur ?En attente$/)]);
    click('Confirmer la séance');
    click('Oui, confirmer');
    http.expectOne('/api/training-sessions/5/confirm').flush(session({ status: 'AWAITING_CONFIRMATION', requesterConfirmed: true }));
    open('ACCEPTED', saved);
    expect(confirmations()).toEqual([expect.stringMatching(/Confirmé$/), expect.stringMatching(/En attente$/)]);
    expect(labels()).toEqual([]);
    expect(text()).toContain('Il manque la confirmation du formateur');
  });

  it('permet encore de confirmer si seul l’autre participant l’a fait', () => {
    open('ACCEPTED', [session({ status: 'AWAITING_CONFIRMATION', receiverConfirmed: true })]);
    expect(labels()).toEqual(['Confirmer la séance']);
  });

  it('referme la confirmation si l’autre participant fait avancer la séance', () => {
    open('ACCEPTED', [session({ status: 'IN_PROGRESS' })]);
    click('Terminer la séance');
    open('ACCEPTED', [session({ status: 'AWAITING_CONFIRMATION' })]);
    expect(labels()).toEqual(['Confirmer la séance']);
  });

  it('affiche la raison d’un refus et demande une relecture', () => {
    open('ACCEPTED', [session({ scheduledAt: past, meetingLink: LINK })]);
    click('Démarrer la séance');
    click('Oui, démarrer');
    http.expectOne('/api/training-sessions/5/start')
      .flush({ error: 'Seule une séance programmée peut démarrer' }, { status: 409, statusText: 'KO' });
    fixture.detectChanges();
    expect(element().querySelector('[role=alert]')!.textContent).toContain('Seule une séance programmée peut démarrer.');
    expect(outdated).toBe(1);
  });

  const conflict = "Conflit horaire : un participant possède déjà une formation sur ce créneau";
  const failures = [
    { status: 409, body: { error: conflict }, expected: conflict, refresh: 1 },
    { status: 400, body: { error: 'La date doit être dans le futur' }, expected: 'La date doit être dans le futur', refresh: 0 },
    { status: 400, body: { status: 400, error: 'Bad Request' }, expected: 'Vérifie la date, l’heure et la durée.', refresh: 0 },
    { status: 403, body: {}, expected: "Tu n'es pas autorisé", refresh: 1 },
    { status: 503, body: {}, expected: 'temporairement indisponible', refresh: 0 },
  ];
  for (const { status, body, expected, refresh } of failures) {
    it(`garde la saisie après une erreur ${status} (« ${expected} »)`, () => {
      open('ACCEPTED', []);
      click('Programmer une séance');
      fill('date', '2999-07-01');
      fill('time', '09:00');
      click('Programmer la séance');
      http.expectOne('/api/training-sessions').flush(body, { status, statusText: 'KO' });
      fixture.detectChanges();
      expect(element().querySelector('[role=alert]')!.textContent).toContain(expected);
      expect(value('date')).toBe('2999-07-01');
      expect(element().querySelector<HTMLButtonElement>('[type=submit]')!.disabled).toBe(false);
      expect(outdated).toBe(refresh);
    });
  }

  it('ferme le formulaire sans rien envoyer', () => {
    open('ACCEPTED', [session()]);
    click('Reprogrammer');
    click('Fermer le formulaire');
    expect(element().querySelector('form')).toBeNull();
    expect(labels()).toEqual(['Générer le lien Jitsi', 'Reprogrammer']);
    expect(saved).toEqual([]);
  });

  it('ferme le formulaire si l’autre participant programme une séance entre-temps', () => {
    open('ACCEPTED', []);
    click('Programmer une séance');
    open('ACCEPTED', [session()]);
    expect(element().querySelector('form')).toBeNull();
  });
});

describe('Programmation depuis la page Mes échanges', () => {
  it('actualise la carte « Prochain échange programmé »', () => {
    TestBed.configureTestingModule({
      imports: [ExchangePage],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: AuthService, useValue: { user: signal({ id: 'me' }) } }],
    });
    const fixture = TestBed.createComponent(ExchangePage);
    const http = TestBed.inject(HttpTestingController);
    const page = fixture.nativeElement as HTMLElement;
    const click = (label: string) => {
      [...page.querySelectorAll('button')].find(button => button.textContent!.trim() === label)!.click();
      fixture.detectChanges();
    };
    const sessionsUrl = '/api/training-sessions/exchange/1';
    fixture.detectChanges();
    http.expectOne('/api/exchanges/partners').flush([]);
    http.expectOne('/api/exchanges/my').flush([exchange('ACCEPTED')]);
    http.expectOne(sessionsUrl).flush([]);
    fixture.detectChanges();
    expect(page.querySelector('.next')!.textContent).toContain("Aucune séance n'est programmée");

    click('Voir les détails');
    http.expectOne('/api/exchanges/1').flush(exchange('ACCEPTED'));
    http.expectOne(sessionsUrl).flush([]);
    fixture.detectChanges();
    click('Programmer une séance');
    for (const [type, value] of [['date', '2999-03-04'], ['time', '14:30']]) {
      const input = page.querySelector<HTMLInputElement>(`input[type=${type}]`)!;
      input.value = value;
      input.dispatchEvent(new Event('input'));
    }
    click('Programmer la séance');
    http.expectOne('/api/training-sessions').flush(session());
    fixture.detectChanges();
    expect(page.querySelector('app-exchange-sessions')!.textContent).not.toContain('Programmer une séance');

    http.expectOne('/api/exchanges/partners').flush([]);
    http.expectOne('/api/exchanges/my').flush([exchange('ACCEPTED')]);
    http.match(sessionsUrl).forEach(call => call.flush([session()]));
    http.expectOne('/api/exchanges/1').flush(exchange('ACCEPTED'));
    fixture.detectChanges();
    expect(page.querySelector('.next')!.textContent).toContain('4 mars 2999');
    expect(page.querySelector('app-exchange-sessions')!.textContent).toContain('Séance programmée.');
  });
});

describe('Cycle de vie depuis la page Mes échanges', () => {
  const sessionsUrl = '/api/training-sessions/exchange/1';
  let fixture: ComponentFixture<ExchangePage>;
  let http: HttpTestingController;
  let page: HTMLElement;
  const click = (label: string) => {
    [...page.querySelectorAll('button')].find(button => button.textContent!.trim() === label)!.click();
    fixture.detectChanges();
  };
  const statistics = (completed: number) => http.expectOne('/api/exchanges/statistics/my').flush({
    totalExchanges: 1, pending: 0, accepted: 1 - completed, rejected: 0, cancelled: 0, completed, completionRate: 0,
  });
  /** Relecture complète : liste, statistiques, détails et séances. */
  const refresh = (status: ExchangeStatus, current: TrainingSession) => {
    fixture.detectChanges();
    statistics(+(status === 'COMPLETED'));
    http.expectOne('/api/exchanges/partners').flush([]);
    http.expectOne('/api/exchanges/my').flush([exchange(status)]);
    http.expectOne('/api/exchanges/1').flush(exchange(status));
    http.match(sessionsUrl).forEach(call => call.flush([current]));
    fixture.detectChanges();
  };
  const awaiting = session({ status: 'AWAITING_CONFIRMATION', receiverConfirmed: true });

  beforeEach(() => {
    vi.useFakeTimers();
    TestBed.configureTestingModule({
      imports: [ExchangePage],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: AuthService, useValue: { user: signal({ id: 'me' }) } }],
    });
    fixture = TestBed.createComponent(ExchangePage);
    http = TestBed.inject(HttpTestingController);
    page = fixture.nativeElement;
    fixture.detectChanges();
    statistics(0);
    http.expectOne('/api/exchanges/partners').flush([]);
    http.expectOne('/api/exchanges/my').flush([exchange('ACCEPTED')]);
    http.expectOne(sessionsUrl).flush([awaiting]);
    http.expectOne('/api/skills/7').flush({ id: 7, name: 'Photographie', description: null, categoryName: null });
    fixture.detectChanges();
    click('Voir les détails');
    http.expectOne('/api/exchanges/1').flush(exchange('ACCEPTED'));
    http.expectOne(sessionsUrl).flush([awaiting]);
    fixture.detectChanges();
  });
  afterEach(() => {
    http.verify();
    fixture.destroy();
    vi.useRealTimers();
  });

  it('actualise séance, échange et statistiques après la seconde confirmation, sans appeler /complete', () => {
    click('Confirmer la séance');
    click('Oui, confirmer');
    const done = session({ status: 'COMPLETED', requesterConfirmed: true, receiverConfirmed: true });
    http.expectOne('/api/training-sessions/5/confirm').flush(done);
    http.expectNone('/api/exchanges/1/complete');
    refresh('COMPLETED', done);
    expect(page.querySelector('.exchange .badge')!.textContent).toBe('Terminé');
    expect(page.querySelector('.statistics')!.textContent).toMatch(/Terminés\s*1/);
    expect(page.querySelectorAll('.confirmations .badge-success').length).toBe(2);
    expect(page.querySelector('app-exchange-sessions')!.textContent).toContain("l'échange est terminé");
    vi.advanceTimersByTime(POLLING_INTERVAL * 2);
  });

  it('relit l’état régulièrement et n’actualise la page que s’il a changé', () => {
    vi.advanceTimersByTime(POLLING_INTERVAL);
    http.expectOne('/api/exchanges/1').flush(exchange('ACCEPTED'));
    http.expectOne(sessionsUrl).flush([awaiting]);
    fixture.detectChanges();
    http.expectNone('/api/exchanges/my');

    const changed = { ...awaiting, receiverConfirmed: false };
    vi.advanceTimersByTime(POLLING_INTERVAL);
    http.expectOne('/api/exchanges/1').flush(exchange('ACCEPTED'));
    http.expectOne(sessionsUrl).flush([changed]);
    refresh('ACCEPTED', changed);
    expect(page.querySelectorAll('.confirmations .badge-success').length).toBe(0);
  });

  it('garde l’affichage si une relecture automatique échoue', () => {
    vi.advanceTimersByTime(POLLING_INTERVAL);
    http.match(sessionsUrl);
    http.expectOne('/api/exchanges/1').flush('', { status: 503, statusText: 'KO' });
    fixture.detectChanges();
    expect(page.querySelector('.confirmations')).not.toBeNull();
  });

  it('actualise à la demande', () => {
    click('Actualiser');
    refresh('ACCEPTED', awaiting);
    expect(page.querySelector('.refresh')!.textContent).toContain('Actualiser');
  });
});
