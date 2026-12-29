import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { ExchangePage } from './exchange-page';
import { Exchange, ExchangeStatus, PartnerName, partnerOf } from './exchange.models';

const TEACHER = '3f0c8a52-0000-4000-8000-000000000001';
const LEARNER = '3f0c8a52-0000-4000-8000-000000000002';
const exchange = (id: number, requester: string | null, receiver: string | null, status: ExchangeStatus = 'PENDING'): Exchange => ({
  id, skillId: 7, status, createdAt: `2026-01-0${id}T10:00:00`, completedAt: null,
  requesterKeycloakId: requester, receiverKeycloakId: receiver,
});
const names: PartnerName[] = [
  { keycloakId: TEACHER, firstName: 'Élodie', lastName: 'Ben Ali' },
  { keycloakId: LEARNER, firstName: 'Sami', lastName: null },
];

describe('partnerOf', () => {
  const known = new Map(names.map(name => [name.keycloakId, name]));

  it("donne le formateur à l'apprenant et l'apprenant au formateur", () => {
    expect(partnerOf(exchange(1, 'me', TEACHER), 'sent', known)).toEqual({ role: 'Formateur', name: 'Élodie Ben Ali', initials: 'ÉB' });
    expect(partnerOf(exchange(1, LEARNER, 'me'), 'received', known)).toEqual({ role: 'Apprenant', name: 'Sami', initials: 'S' });
  });
  it('reste neutre si le nom, l’identifiant ou le sens est inconnu', () => {
    const blank = new Map([[TEACHER, { keycloakId: TEACHER, firstName: ' ', lastName: null }]]);
    expect(partnerOf(exchange(1, 'me', TEACHER), 'sent', blank).name).toBeNull();
    expect(partnerOf(exchange(1, 'me', null), 'sent', known)).toEqual({ role: 'Formateur', name: null, initials: '' });
    expect(partnerOf(exchange(1, null, null), null, known).role).toBe('Partenaire');
  });
});

describe('Partenaire dans Mes échanges', () => {
  let fixture: ComponentFixture<ExchangePage>;
  let http: HttpTestingController;
  let root: HTMLElement;
  const clean = (element: Element | null | undefined) => element?.textContent?.replace(/\s+/g, ' ').trim() ?? '';
  const cards = (selector: string) => [...root.querySelectorAll('.exchange')].map(card => clean(card.querySelector(selector)));
  const click = (label: string) => {
    [...root.querySelectorAll('button')].find(button => button.textContent?.trim() === label)!.click();
    fixture.detectChanges();
  };
  const mine = [exchange(3, 'me', TEACHER, 'ACCEPTED'), exchange(2, LEARNER, 'me', 'COMPLETED'), exchange(1, 'me', TEACHER, 'COMPLETED')];

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [ExchangePage],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: AuthService, useValue: { user: signal({ id: 'me' }) } }],
    });
    fixture = TestBed.createComponent(ExchangePage);
    http = TestBed.inject(HttpTestingController);
    root = fixture.nativeElement;
    fixture.detectChanges();
    http.expectOne('/api/exchanges/statistics/my').flush('', { status: 503, statusText: 'KO' });
    http.expectOne('/api/exchanges/my').flush(mine);
    http.expectOne('/api/skills/7').flush({ id: 7, name: 'Photographie', description: null, categoryName: 'Arts' });
    http.expectOne('/api/training-sessions/exchange/3').flush([{
      id: 5, exchangeId: 3, scheduledAt: '2999-03-04T14:30:00', durationMinutes: 60, meetingLink: null, status: 'SCHEDULED',
      requesterConfirmed: false, receiverConfirmed: false, completedAt: null,
    }]);
    fixture.detectChanges();
  });
  afterEach(() => http.verify());

  it('affiche le nom et les initiales partout, avec un seul appel et sans identifiant technique', () => {
    expect(cards('.name')).toEqual(['Formateur', 'Apprenant', 'Formateur']);
    http.expectOne('/api/exchanges/partners').flush(names);
    fixture.detectChanges();
    expect(cards('.name')).toEqual(['Élodie Ben Ali', 'Sami', 'Élodie Ben Ali']);
    expect(cards('.avatar')).toEqual(['ÉB', 'S', 'ÉB']);
    expect(clean(root.querySelector('.next app-exchange-partner'))).toBe('ÉB Élodie Ben Ali');

    click('Voir les détails');
    http.expectOne('/api/exchanges/3').flush(mine[0]);
    http.expectOne('/api/training-sessions/exchange/3').flush([]);
    fixture.detectChanges();
    expect(clean(root.querySelector('app-exchange-details dl'))).toContain('Formateur ÉB Élodie Ben Ali');

    click('Historique');
    http.expectOne(request => request.url === '/api/exchanges/history')
      .flush({ content: mine, page: { number: 0, size: 10, totalElements: 3, totalPages: 1 } });
    fixture.detectChanges();
    expect(cards('.name')).toEqual(['Élodie Ben Ali', 'Sami', 'Élodie Ben Ali']);
    expect(root.innerHTML).not.toContain('3f0c8a52');
  });

  it('garde les échanges utilisables si les noms sont indisponibles', () => {
    http.expectOne('/api/exchanges/partners').flush('', { status: 503, statusText: 'KO' });
    fixture.detectChanges();
    expect(cards('.name')).toEqual(['Formateur', 'Apprenant', 'Formateur']);
    expect(cards('.avatar')).toEqual(['', '', '']);
    expect(root.querySelector('.list [role=alert]')).toBeNull();

    click('Voir les détails');
    http.expectOne('/api/exchanges/3').flush(mine[0]);
    http.expectOne('/api/training-sessions/exchange/3').flush([]);
    fixture.detectChanges();
    expect(clean(root.querySelector('app-exchange-details dl'))).toMatch(/Formateur ?Nom indisponible/);
  });
});
