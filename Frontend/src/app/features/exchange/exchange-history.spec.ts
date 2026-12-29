import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { ExchangeHistory } from './exchange-history';
import { ExchangePage } from './exchange-page';
import { Exchange, SpringPage } from './exchange.models';

const exchange = (id: number, changes: Partial<Exchange> = {}): Exchange => ({
  id, skillId: 7, status: 'COMPLETED', createdAt: '2026-03-04T10:00:00', completedAt: null,
  requesterKeycloakId: 'me', receiverKeycloakId: 'other', ...changes,
});
const pageOf = (content: Exchange[], number = 0, totalPages = 1): SpringPage<Exchange> =>
  ({ content, page: { number, size: 10, totalElements: totalPages * 10, totalPages } });
const history = (params: string) => `/api/exchanges/history?${params}&size=10`;
const skill = { id: 7, name: 'Photographie', description: null, categoryName: 'Arts' };
const providers = [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
  { provide: AuthService, useValue: { user: signal({ id: 'me' }) } }];

describe('ExchangeHistory', () => {
  let fixture: ComponentFixture<ExchangeHistory>;
  let http: HttpTestingController;
  let root: HTMLElement;
  const text = () => root.textContent!.replace(/\s+/g, ' ');
  const button = (label: string) => [...root.querySelectorAll('button')].find(item => item.textContent!.trim() === label);
  const click = (label: string) => {
    button(label)!.click();
    fixture.detectChanges();
  };
  const set = (selector: string, value: string) => {
    const input = root.querySelector<HTMLInputElement | HTMLSelectElement>(selector)!;
    input.value = value;
    input.dispatchEvent(new Event('change'));
    fixture.detectChanges();
  };
  const reply = (params: string, body: SpringPage<Exchange>) => {
    http.expectOne(history(params)).flush(body);
    fixture.detectChanges();
  };

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [ExchangeHistory], providers });
    fixture = TestBed.createComponent(ExchangeHistory);
    fixture.componentRef.setInput('skills', new Map([[7, skill]]));
    http = TestBed.inject(HttpTestingController);
    root = fixture.nativeElement;
    fixture.detectChanges();
  });
  it('confirme le retrait uniquement pour un échange clos', () => {
    reply('page=0', pageOf([exchange(42), exchange(43, { status: 'ACCEPTED' }), exchange(44, { status: 'PENDING' })]));
    expect(root.querySelectorAll('.history-remove').length).toBe(1);
    let changes = 0;
    fixture.componentInstance.changed.subscribe(() => changes++);
    click('Supprimer de mon historique');
    click('Annuler');
    http.expectNone('/api/exchanges/42');
    click('Supprimer de mon historique');
    click('Confirmer le retrait');
    http.expectOne({ method: 'DELETE', url: '/api/exchanges/42' }).flush(null, { status: 204, statusText: 'No Content' });
    expect(changes).toBe(1);
  });

  afterEach(() => http.verify());

  it('affiche compétence, direction, date de création et statut', () => {
    expect(text()).toContain("Chargement de l'historique");
    reply('page=0', pageOf([exchange(1), exchange(2, { requesterKeycloakId: 'other', receiverKeycloakId: 'me', status: 'REJECTED' })]));
    const cards = [...root.querySelectorAll('.exchange')].map(card => card.textContent!.replace(/\s+/g, ' '));
    expect(cards[0]).toMatch(/Photographie.*Demande envoyée.*4 mars 2026.*Terminé/);
    expect(cards[1]).toMatch(/Demande reçue.*Refusé/);
    expect(text()).toContain('création des échanges');
    expect(button('Suivant')).toBeUndefined();
  });

  it('demande chaque page au backend', () => {
    reply('page=0', pageOf([exchange(1)], 0, 3));
    expect(text()).toContain('30 échanges · page 1 sur 3');
    expect(button('Précédent')!.disabled).toBe(true);
    const next = button('Suivant')!;
    next.click();
    next.click();
    fixture.detectChanges();
    reply('page=1', pageOf([exchange(2)], 1, 3));
    expect(text()).toContain('page 2 sur 3');
    click('Suivant');
    reply('page=2', pageOf([exchange(3)], 2, 3));
    expect(button('Suivant')!.disabled).toBe(true);
    click('Précédent');
    reply('page=1', pageOf([exchange(2)], 1, 3));
  });

  it('envoie les filtres remplis et revient à la première page', () => {
    reply('page=0', pageOf([exchange(1)], 0, 3));
    click('Suivant');
    reply('page=1', pageOf([exchange(2)], 1, 3));
    set('#history-status', 'COMPLETED');
    reply('status=COMPLETED&page=0', pageOf([exchange(1)], 0, 3));
    set('#history-start', '2026-03-01');
    reply('status=COMPLETED&startDate=2026-03-01&page=0', pageOf([exchange(1)]));
    set('#history-end', '2026-03-01');
    reply('status=COMPLETED&startDate=2026-03-01&endDate=2026-03-01&page=0', pageOf([], 0, 0));
    expect(text()).toContain('Aucun échange ne correspond à ces filtres');
    click('Réinitialiser');
    reply('page=0', pageOf([exchange(1)]));
    expect(root.querySelector<HTMLInputElement>('#history-start')!.value).toBe('');
    expect(root.querySelector<HTMLSelectElement>('#history-status')!.value).toBe('');
  });

  it('refuse une période inversée sans appeler le backend', () => {
    reply('page=0', pageOf([exchange(1)]));
    set('#history-end', '2026-03-01');
    const obsolete = http.expectOne(history('endDate=2026-03-01&page=0'));
    set('#history-start', '2026-03-02');
    expect(obsolete.cancelled).toBe(true);
    http.expectNone(request => request.url.includes('history'));
    expect(root.querySelector('[role=alert]')!.textContent).toContain('date de début');
    expect(root.querySelector('.exchange')).toBeNull();
    set('#history-end', '2026-03-05');
    reply('startDate=2026-03-02&endDate=2026-03-05&page=0', pageOf([exchange(1)]));
    expect(root.querySelector('[role=alert]')).toBeNull();
  });

  it('gère l’historique vide', () => {
    reply('page=0', pageOf([], 0, 0));
    expect(text()).toContain('Ton historique est vide');
  });

  it('gère l’erreur puis réessaie la même recherche', () => {
    reply('page=0', pageOf([exchange(1)], 0, 2));
    click('Suivant');
    http.expectOne(history('page=1')).flush('', { status: 503, statusText: 'KO' });
    fixture.detectChanges();
    expect(root.querySelector('[role=alert]')!.textContent).toContain('indisponible');
    click('Réessayer');
    reply('page=1', pageOf([exchange(2)], 1, 2));
    expect(text()).toContain('page 2 sur 2');
  });

  it('revient à la dernière page existante si la liste a raccourci', () => {
    reply('page=0', pageOf([exchange(1)], 0, 3));
    click('Suivant');
    reply('page=1', pageOf([], 1, 1));
    reply('page=0', pageOf([exchange(1)]));
    expect(root.querySelectorAll('.exchange').length).toBe(1);
  });

  it('ouvre les détails et les garde ouverts pendant une relecture', () => {
    const details = () => {
      http.expectOne('/api/exchanges/1').flush(exchange(1));
      http.expectOne('/api/training-sessions/exchange/1').flush([]);
      fixture.detectChanges();
    };
    reply('page=0', pageOf([exchange(1)]));
    click('Voir les détails');
    details();
    expect(root.querySelector('app-exchange-details')!.textContent).toContain('Arts');

    fixture.componentRef.setInput('version', 1);
    fixture.detectChanges();
    expect(root.querySelector('app-exchange-details')).not.toBeNull();
    reply('page=0', pageOf([exchange(1)]));
    details();
  });
});

describe('Onglets de Mes échanges', () => {
  it('passe à l’historique puis retrouve Mes demandes avec ses filtres', () => {
    TestBed.configureTestingModule({ imports: [ExchangePage], providers });
    const fixture = TestBed.createComponent(ExchangePage);
    const http = TestBed.inject(HttpTestingController);
    const root: HTMLElement = fixture.nativeElement;
    const tab = (name: string) => root.querySelector<HTMLButtonElement>(`#tab-${name}`)!;
    const click = (element: HTMLElement) => {
      element.click();
      fixture.detectChanges();
    };
    fixture.detectChanges();
    http.expectOne('/api/exchanges/statistics/my').flush({
      totalExchanges: 1, pending: 0, accepted: 0, rejected: 0, cancelled: 0, completed: 1, completionRate: 100,
    });
    http.expectOne('/api/exchanges/partners').flush([]);
    http.expectOne('/api/exchanges/my').flush([exchange(1)]);
    http.expectOne('/api/skills/7').flush(skill);
    fixture.detectChanges();
    expect(tab('requests').getAttribute('aria-selected')).toBe('true');
    click([...root.querySelectorAll<HTMLElement>('.directions button')][2]);

    click(tab('history'));
    expect(root.querySelector('.columns')).toBeNull();
    http.expectOne(history('page=0')).flush(pageOf([exchange(1), exchange(2, { skillId: 8 })]));
    http.expectOne('/api/skills/8').flush({ ...skill, id: 8, name: 'Guitare' });
    fixture.detectChanges();
    expect([...root.querySelectorAll('.exchange h3')].map(item => item.textContent)).toEqual(['Photographie', 'Guitare']);

    click(tab('requests'));
    expect(root.querySelector('.directions [aria-pressed=true]')!.textContent).toContain('Envoyés');
    expect(root.querySelectorAll('.exchange').length).toBe(1);
    http.verify();
  });
});
