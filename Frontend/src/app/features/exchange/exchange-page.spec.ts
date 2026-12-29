import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { ExchangePage } from './exchange-page';
import { Exchange, ExchangeStatus, TrainingSession, formatDuration, nextSession, weekOf } from './exchange.models';

const exchange = (id: number, status: ExchangeStatus, sent: boolean): Exchange => ({
  id, skillId: 7, status, createdAt: `2026-01-0${id}T10:00:00`, completedAt: null,
  requesterKeycloakId: sent ? 'me' : 'other', receiverKeycloakId: sent ? 'other' : 'me',
});
const session = (id: number, scheduledAt: string, status: TrainingSession['status'] = 'SCHEDULED'): TrainingSession => ({
  id, exchangeId: 2, scheduledAt, durationMinutes: 90, meetingLink: null, status,
  requesterConfirmed: false, receiverConfirmed: false, completedAt: null,
});
const statistics = { totalExchanges: 3, pending: 1, accepted: 1, rejected: 0, cancelled: 0, completed: 1, completionRate: 33.33 };

describe('nextSession', () => {
  it('choisit la séance programmée à venir la plus proche', () => {
    const now = new Date('2026-05-01T12:00:00+01:00');
    const sessions = [
      session(1, '2026-05-01T10:00:00'),
      session(2, '2026-05-02T09:00:00', 'CANCELLED'),
      session(3, '2026-05-09T09:00:00'),
      session(4, '2026-05-04T09:00:00'),
    ];
    expect(nextSession(sessions, now)?.id).toBe(4);
    expect(nextSession(sessions.slice(0, 2), now)).toBeNull();
  });
  it('situe la séance dans sa semaine, du lundi au dimanche', () => {
    const week = weekOf('2026-03-01T23:30:00'); // un dimanche
    expect(week.month).toBe('mars 2026');
    expect(week.days.map(({ day }) => day)).toEqual([23, 24, 25, 26, 27, 28, 1]);
    expect(week.days.findIndex(({ selected }) => selected)).toBe(6);
  });
  it('formate les durées', () => expect([45, 60, 65].map(formatDuration)).toEqual(['45 min', '1 h', '1 h 05']));
});

describe('ExchangePage', () => {
  let fixture: ComponentFixture<ExchangePage>;
  let http: HttpTestingController;
  const page = () => fixture.nativeElement as HTMLElement;
  const text = (selector: string) => page().querySelector(selector)?.textContent?.replace(/\s+/g, ' ').trim() ?? '';
  const click = (label: string) => {
    [...page().querySelectorAll('button')].find(button => button.textContent?.trim() === label)!.click();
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

  const loadThree = () => {
    http.expectOne('/api/exchanges/statistics/my').flush(statistics);
    http.expectOne('/api/exchanges/partners').flush([]);
    http.expectOne('/api/exchanges/my').flush([exchange(1, 'PENDING', true), exchange(2, 'ACCEPTED', false), exchange(3, 'COMPLETED', true)]);
    http.expectOne('/api/skills/7').flush({ id: 7, name: 'Photographie', description: null, categoryName: 'Arts' });
  };

  it('affiche et filtre les échanges, sans prendre un échange accepté pour une séance', () => {
    expect(text('.list')).toContain('Chargement');
    loadThree();
    http.expectOne('/api/training-sessions/exchange/2').flush([]);
    http.verify();
    fixture.detectChanges();

    expect(text('.statistics')).toMatch(/^En attente ?1 ?Acceptés ?1 ?Terminés ?1$/);
    expect(page().querySelectorAll('.exchange').length).toBe(3);
    expect(text('.exchange')).toContain('Terminé');
    expect(text('.next')).toContain("Aucune séance n'est programmée");

    click('Reçus');
    expect(page().querySelectorAll('.exchange').length).toBe(1);
    expect(text('.exchange')).toContain('Tu enseignes');
    const select = page().querySelector('select')!;
    select.value = 'PENDING';
    select.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    expect(text('.list')).toContain('Aucun échange ne correspond');
    click('Réinitialiser les filtres');
    expect(page().querySelectorAll('.exchange').length).toBe(3);
    expect(select.value).toBe('all');
  });

  it('affiche la prochaine séance réelle et les détails', () => {
    loadThree();
    http.expectOne('/api/training-sessions/exchange/2').flush([session(5, '2999-03-04T14:30:00')]);
    fixture.detectChanges();
    expect(text('.next')).toContain('Photographie');
    expect(text('.next')).toContain('4 mars 2999');
    expect(text('.next .selected b')).toBe('4');

    click('Voir les détails');
    http.expectOne('/api/exchanges/3').flush(exchange(3, 'COMPLETED', true));
    http.expectOne('/api/training-sessions/exchange/3').flush([]);
    fixture.detectChanges();
    expect(text('app-exchange-details')).toContain('Arts');
    expect(text('app-exchange-details .reference')).toBe('Échange n° 3');
  });

  it("n'annonce pas « aucune séance » si leur lecture échoue", () => {
    loadThree();
    http.expectOne('/api/training-sessions/exchange/2').flush('', { status: 503, statusText: 'KO' });
    fixture.detectChanges();
    expect(text('.next')).not.toContain('Aucune séance');
    expect(text('.next')).toContain("n'ont pas pu être chargées");
  });

  it('gère la liste vide', () => {
    http.expectOne('/api/exchanges/partners').flush([]);
    http.expectOne('/api/exchanges/my').flush([]);
    fixture.detectChanges();
    expect(text('.list')).toContain("Tu n'as pas encore d'échange");
  });

  it("gère l'erreur puis recharge", () => {
    http.expectOne('/api/exchanges/statistics/my').flush('', { status: 503, statusText: 'KO' });
    http.expectOne('/api/exchanges/partners').flush([]);
    http.expectOne('/api/exchanges/my').flush('', { status: 503, statusText: 'KO' });
    fixture.detectChanges();
    expect(text('.list')).toContain('indisponible');
    expect(text('.statistics').match(/—/g)?.length).toBe(3);
    click('Réessayer');
    loadThree();
    fixture.detectChanges();
    expect(page().querySelectorAll('.exchange').length).toBe(3);
  });
});
