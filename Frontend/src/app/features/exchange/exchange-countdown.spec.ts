import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { sessionIcs } from './exchange-agenda';
import { ExchangeCountdown } from './exchange-countdown';
import { ExchangePage } from './exchange-page';
import { TrainingSession, backendInstant, backendToday, countdown, formatDateTime, nextSession, weekOf } from './exchange.models';

const session = (changes: Partial<TrainingSession> = {}): TrainingSession => ({
  id: 5, exchangeId: 2, scheduledAt: '2027-01-06T14:30:00', durationMinutes: 90, meetingLink: null, status: 'SCHEDULED',
  requesterConfirmed: false, receiverConfirmed: false, completedAt: null, ...changes,
});
/** Instant écrit avec son décalage : les tests ne dépendent pas du fuseau de la machine. */
const at = (value: string) => new Date(value).getTime();

describe('Heures du backend (Africa/Tunis)', () => {
  it("lit l'heure de Tunis, quel que soit le fuseau du navigateur", () => {
    expect(backendInstant('2027-01-06T14:30:00')).toBe(at('2027-01-06T13:30:00Z'));
    expect(backendInstant('2027-07-06T14:30:00.123456')).toBe(at('2027-07-06T13:30:00Z'));
  });
  it('garde une séance commencée ou en cours comme prochaine séance', () => {
    const now = new Date('2027-01-06T15:00:00+01:00');
    expect(nextSession([session({ id: 1 }), session({ id: 2, scheduledAt: '2027-01-08T10:00:00' })], now)?.id).toBe(1);
    expect(nextSession([session({ id: 1, scheduledAt: '2027-01-06T12:00:00' })], now)).toBeNull();
    expect(nextSession([session({ id: 1, scheduledAt: '2027-01-06T14:00:00', status: 'IN_PROGRESS' })], now)?.id).toBe(1);
    expect(nextSession([session({ id: 1, scheduledAt: '2027-01-06T12:00:00', status: 'IN_PROGRESS' })], now)).toBeNull();
    expect(nextSession([session({ status: 'CANCELLED' }), session({ status: 'COMPLETED' })], now)).toBeNull();
  });
});

describe('countdown', () => {
  const before = (now: string) => {
    const result = countdown(session(), at(now));
    return result.phase === 'before' ? result.units.map(unit => unit.value + unit.label).join(' ') : result.phase;
  };

  it("n'affiche que les unités utiles", () => {
    expect(before('2027-01-04T11:15:52+01:00')).toBe('2j 03h 14min 08s');
    expect(before('2027-01-06T12:29:30+01:00')).toBe('2h 00min 30s');
    expect(before('2027-01-06T14:25:00+01:00')).toBe('5min 00s');
    expect(before('2027-01-06T14:29:59.400+01:00')).toBe('1s');
    expect(countdown(session(), at('2027-01-05T14:29:59+01:00'))).toMatchObject({ spoken: '1 jour 1 seconde' });
  });
  it("annonce l'heure de la séance tant qu'elle est programmée ou en cours", () => {
    expect(before('2027-01-06T14:30:00+01:00')).toBe('now');
    expect(before('2027-01-06T15:59:59+01:00')).toBe('now');
    expect(before('2027-01-06T16:00:00+01:00')).toBe('none');
    expect(countdown(session({ status: 'IN_PROGRESS' }), at('2027-01-06T15:00:00+01:00')).phase).toBe('now');
    expect(countdown(session({ status: 'IN_PROGRESS' }), at('2027-01-06T17:00:00+01:00')).phase).toBe('none');
  });
  it("n'affiche rien pour une séance annulée, terminée ou en attente de confirmation", () => {
    for (const status of ['CANCELLED', 'COMPLETED', 'AWAITING_CONFIRMATION'] as const) {
      expect(countdown(session({ status }), at('2027-01-01T10:00:00+01:00')).phase).toBe('none');
    }
  });
});

describe('ExchangeCountdown', () => {
  let fixture: ComponentFixture<ExchangeCountdown>;
  const shown = () => (fixture.nativeElement as HTMLElement).textContent!.replace(/\s+/g, ' ').trim();

  beforeEach(() => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date('2027-01-06T14:29:58+01:00'));
    fixture = TestBed.createComponent(ExchangeCountdown);
    fixture.componentRef.setInput('session', session());
    fixture.detectChanges();
  });
  afterEach(() => vi.useRealTimers());

  it("décompte chaque seconde jusqu'à l'heure de la séance", () => {
    expect(shown()).toBe('2s');
    expect(fixture.nativeElement.querySelector('[role=timer]').getAttribute('aria-label')).toBe('Début dans 2 secondes');
    vi.advanceTimersByTime(1000);
    fixture.detectChanges();
    expect(shown()).toBe('1s');
    vi.advanceTimersByTime(1000);
    fixture.detectChanges();
    expect(shown()).toBe("C'est l'heure de ta séance");
  });
  it('repart de la nouvelle date après une reprogrammation', () => {
    fixture.componentRef.setInput('session', session({ scheduledAt: '2027-01-07T16:30:00' }));
    fixture.detectChanges();
    expect(shown()).toBe('1j02h00min02s');
  });
  it("disparaît si la séance est annulée et libère le timer à la destruction", () => {
    fixture.componentRef.setInput('session', session({ status: 'CANCELLED' }));
    fixture.detectChanges();
    expect(shown()).toBe('');
    expect(vi.getTimerCount()).toBe(1);
    fixture.destroy();
    expect(vi.getTimerCount()).toBe(0);
  });
});

describe('sessionIcs', () => {
  const now = new Date('2026-12-21T09:05:00Z');
  const lines = (ics: string) => ics.replace(/\r\n /g, '').split('\r\n');

  it("décrit la séance à l'heure du backend, avec sa fin et son lien", () => {
    const ics = sessionIcs(session({ scheduledAt: '2027-01-06T23:30:00', meetingLink: 'https://meet.jit.si/skillswap-5' }),
      'Cuisine, pâtisserie; bases', now);
    expect(ics.endsWith('\r\n')).toBe(true);
    expect(ics.split('\r\n').every(line => new TextEncoder().encode(line).length <= 75)).toBe(true);
    expect(lines(ics)).toEqual(expect.arrayContaining([
      'BEGIN:VCALENDAR', 'VERSION:2.0', 'TZID:Africa/Tunis', 'TZOFFSETTO:+0100',
      'UID:skillswap-session-5@skillswap', 'DTSTAMP:20261221T090500Z',
      'DTSTART;TZID=Africa/Tunis:20270106T233000', 'DTEND;TZID=Africa/Tunis:20270107T010000',
      'SUMMARY:Cuisine\\, pâtisserie\\; bases',
      'LOCATION:https://meet.jit.si/skillswap-5', 'URL:https://meet.jit.si/skillswap-5',
      'END:VEVENT', 'END:VCALENDAR',
    ]));
  });
  it("n'ajoute aucun lien absent ou invalide, et suit la reprogrammation", () => {
    for (const meetingLink of [null, 'javascript:alert(1)', 'https://a b']) {
      expect(sessionIcs(session({ meetingLink }), 'Cuisine', now)).not.toMatch(/LOCATION|URL|DESCRIPTION/);
    }
    const moved = lines(sessionIcs(session({ scheduledAt: '2027-02-01T09:00:00', durationMinutes: 45 }), 'Cuisine', now));
    expect(moved).toContain('DTSTART;TZID=Africa/Tunis:20270201T090000');
    expect(moved).toContain('DTEND;TZID=Africa/Tunis:20270201T094500');
    expect(moved).toContain('UID:skillswap-session-5@skillswap');
  });
  it('replie les longues lignes sans couper un caractère', () => {
    const name = 'É'.repeat(60);
    const ics = sessionIcs(session(), name, now);
    expect(ics.split('\r\n').every(line => new TextEncoder().encode(line).length <= 75)).toBe(true);
    expect(lines(ics)).toContain(`SUMMARY:${name}`);
  });
});

describe('Carte Prochain échange programmé', () => {
  let fixture: ComponentFixture<ExchangePage>;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [ExchangePage],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: AuthService, useValue: { user: signal({ id: 'me' }) } }],
    });
    fixture = TestBed.createComponent(ExchangePage);
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
    http.expectOne('/api/exchanges/statistics/my').flush('', { status: 503, statusText: 'KO' });
    http.expectOne('/api/exchanges/partners').flush([]);
    http.expectOne('/api/exchanges/my').flush([{
      id: 2, skillId: 7, status: 'ACCEPTED', createdAt: '2026-12-01T10:00:00', completedAt: null,
      requesterKeycloakId: 'me', receiverKeycloakId: 'other',
    }]);
    http.expectOne('/api/skills/7').flush({ id: 7, name: 'Cuisine', description: null, categoryName: null });
    http.expectOne('/api/training-sessions/exchange/2').flush([session({ scheduledAt: '2999-03-04T14:30:00' })]);
    fixture.detectChanges();
  });
  afterEach(() => {
    http.verify();
    vi.restoreAllMocks();
  });

  it('affiche le compte à rebours et télécharge la séance réelle', async () => {
    const next = fixture.nativeElement.querySelector('.next') as HTMLElement;
    expect(next.querySelector('[role=timer]')!.getAttribute('aria-label')).toMatch(/^Début dans \d+ jours/);
    expect(next.querySelector('app-exchange-week')).not.toBeNull();
    expect(next.querySelector('app-exchange-partner')).not.toBeNull();

    const blobs: Blob[] = [];
    vi.spyOn(URL, 'createObjectURL').mockImplementation(blob => (blobs.push(blob as Blob), 'blob:agenda'));
    vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => undefined);
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
      expect(this.download).toBe('seance-skillswap-2999-03-04.ics');
    });
    [...next.querySelectorAll('button')].find(button => button.textContent!.includes('Ajouter à mon agenda'))!.click();

    expect(click).toHaveBeenCalledTimes(1);
    expect(blobs[0].type).toBe('text/calendar;charset=utf-8');
    const content = await blobs[0].text();
    expect(content).toContain('DTSTART;TZID=Africa/Tunis:29990304T143000');
    expect(content).toContain('SUMMARY:Cuisine');
    http.expectNone(() => true);
  });
});

/** Non-régression : séance IN_PROGRESS jamais terminée du 19 décembre, prise pour la prochaine le 21. */
describe('Sélection de la prochaine séance', () => {
  const now = new Date('2026-12-21T15:00:00+01:00');
  const stale = session({ id: 1, scheduledAt: '2026-12-19T19:53:00', durationMinutes: 30, status: 'IN_PROGRESS' });
  const today = session({ id: 2, scheduledAt: '2026-12-21T17:20:00', durationMinutes: 60 });

  it('ignore une séance dont le créneau est dépassé, même IN_PROGRESS', () => {
    expect(nextSession([stale, today], now)?.id).toBe(2);
    expect(countdown(stale, now.getTime()).phase).toBe('none');
    expect(countdown(today, now.getTime())).toMatchObject({ phase: 'before', spoken: '2 heures 20 minutes' });
  });
  it("donne la priorité à la séance en cours, puis à la plus proche à venir", () => {
    const ongoing = session({ id: 3, scheduledAt: '2026-12-21T14:30:00', durationMinutes: 60, status: 'IN_PROGRESS' });
    const started = session({ id: 4, scheduledAt: '2026-12-21T14:50:00', durationMinutes: 30 });
    expect(nextSession([today, started, ongoing], now)?.id).toBe(3);
    expect(nextSession([today, started], now)?.id).toBe(4);
    expect(countdown(started, now.getTime()).phase).toBe('now');
    const later = session({ id: 5, scheduledAt: '2026-12-21T16:00:00' });
    expect(nextSession([today, later, stale], now)?.id).toBe(5);
  });
  it('exclut annulées, terminées et en attente de confirmation', () => {
    const closed = (['CANCELLED', 'COMPLETED', 'AWAITING_CONFIRMATION'] as const)
      .map((status, index) => session({ id: 10 + index, scheduledAt: '2026-12-21T14:45:00', status }));
    expect(nextSession(closed, now)).toBeNull();
    expect(nextSession([...closed, today], now)?.id).toBe(2);
  });
  it("affiche l'heure du backend, quel que soit le fuseau du navigateur", () => {
    expect(formatDateTime('2026-12-21T23:30:00')).toBe('lundi 21 décembre 2026 à 23:30');
    expect(weekOf('2026-12-21T23:30:00').days.find(day => day.selected)?.day).toBe(21);
    expect(backendToday(new Date('2026-12-21T23:30:00Z'))).toBe('2026-12-22');
  });
});

describe('Carte Prochain échange programmé (horloge)', () => {
  beforeEach(() => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date('2026-12-21T17:59:58+01:00'));
  });
  afterEach(() => vi.useRealTimers());

  it('passe à la séance suivante quand le créneau en cours se termine, sans requête', () => {
    TestBed.configureTestingModule({
      imports: [ExchangePage],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: AuthService, useValue: { user: signal({ id: 'me' }) } }],
    });
    const fixture = TestBed.createComponent(ExchangePage);
    const http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
    http.expectOne('/api/exchanges/statistics/my').flush('', { status: 503, statusText: 'KO' });
    http.expectOne('/api/exchanges/partners').flush([]);
    http.expectOne('/api/exchanges/my').flush([{
      id: 2, skillId: 7, status: 'ACCEPTED', createdAt: '2026-12-01T10:00:00', completedAt: null,
      requesterKeycloakId: 'me', receiverKeycloakId: 'other',
    }]);
    http.expectOne('/api/skills/7').flush({ id: 7, name: 'Cuisine', description: null, categoryName: null });
    http.expectOne('/api/training-sessions/exchange/2').flush([
      session({ id: 1, scheduledAt: '2026-12-19T19:53:00', durationMinutes: 30, status: 'IN_PROGRESS' }),
      session({ id: 2, scheduledAt: '2026-12-21T17:20:00', durationMinutes: 40 }),
      session({ id: 3, scheduledAt: '2026-12-22T09:00:00', durationMinutes: 60 }),
    ]);
    fixture.detectChanges();
    const next = () => (fixture.nativeElement as HTMLElement).querySelector('.next')!.textContent!.replace(/\s+/g, ' ');
    expect(next()).toContain('21 décembre 2026 à 17:20');
    expect(next()).toContain("C'est l'heure de ta séance");

    vi.advanceTimersByTime(2000);
    fixture.detectChanges();
    expect(next()).toContain('22 décembre 2026 à 09:00');
    expect(next()).not.toContain("C'est l'heure");
    expect(next()).not.toContain('19 décembre');
    http.verify();
    fixture.destroy();
  });
});
