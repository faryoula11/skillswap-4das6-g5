import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { ExchangePage } from './exchange-page';
import { ExchangeRequest } from './exchange-request';
import { Exchange, PageResponse, SkillOffer } from './exchange.models';

const offer = (id: number, changes: Partial<SkillOffer> = {}): SkillOffer => ({
  id, userId: 'teacher', skillId: 70 + id, skillName: `Compétence ${id}`, categoryName: 'Arts',
  type: 'OFFERED', level: 'EXPERT', description: `Description ${id}`, active: true, ...changes,
});
const pageOf = (content: SkillOffer[], page = 0, last = true): PageResponse<SkillOffer> =>
  ({ content, page, size: 10, totalElements: content.length, totalPages: last ? page + 1 : page + 2, last });
const url = (page: number) => `/api/user-skills?type=OFFERED&page=${page}&size=10`;
const pending: Exchange = {
  id: 42, skillId: 71, status: 'PENDING', createdAt: '2026-12-20T10:00:00', completedAt: null,
  requesterKeycloakId: 'me', receiverKeycloakId: 'teacher',
};
const providers = [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
  { provide: AuthService, useValue: { user: signal({ id: 'me' }) } }];

function tools(fixture: ComponentFixture<unknown>) {
  const root = fixture.nativeElement as HTMLElement;
  const button = (label: string) => [...root.querySelectorAll('button')].find(item => item.textContent!.trim() === label);
  return {
    root, button,
    text: () => root.textContent!.replace(/\s+/g, ' '),
    click: (label: string) => {
      button(label)!.click();
      fixture.detectChanges();
    },
  };
}

describe('ExchangeRequest', () => {
  let fixture: ComponentFixture<ExchangeRequest>;
  let http: HttpTestingController;
  let ui: ReturnType<typeof tools>;
  let created: Exchange[];
  let outdated: number;

  const start = (preselected: SkillOffer | null = null) => {
    fixture = TestBed.createComponent(ExchangeRequest);
    fixture.componentRef.setInput('offer', preselected);
    created = [];
    outdated = 0;
    fixture.componentInstance.created.subscribe(exchange => created.push(exchange));
    fixture.componentInstance.outdated.subscribe(() => outdated++);
    ui = tools(fixture);
    fixture.detectChanges();
  };
  const reply = (page: number, body: PageResponse<SkillOffer>) => {
    http.expectOne(url(page)).flush(body);
    fixture.detectChanges();
  };
  const names = () => [...ui.root.querySelectorAll('li h3')].map(item => item.textContent);

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [ExchangeRequest], providers });
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('n’affiche que les offres actives des autres membres', () => {
    start();
    expect(ui.text()).toContain('Chargement des offres');
    reply(0, pageOf([offer(1), offer(2, { userId: 'me' }), offer(3, { active: false }), offer(4, { type: 'WANTED' })]));
    expect(names()).toEqual(['Compétence 1']);
    expect(ui.button("Voir plus d'offres")).toBeUndefined();
    expect(ui.text()).not.toContain('teacher');
  });

  it('charge la page suivante à la demande, sans doublon', () => {
    start();
    reply(0, pageOf([offer(1), offer(2)], 0, false));
    const more = ui.button("Voir plus d'offres")!;
    more.click();
    more.click();
    reply(1, pageOf([offer(2), offer(3)], 1));
    expect(names()).toEqual(['Compétence 1', 'Compétence 2', 'Compétence 3']);
  });

  it('passe une page qui ne contient que mes offres', () => {
    start();
    reply(0, pageOf([offer(1, { userId: 'me' })], 0, false));
    expect(ui.text()).not.toContain('Aucune offre');
    reply(1, pageOf([offer(2)], 1));
    expect(names()).toEqual(['Compétence 2']);
  });

  it('annonce la liste vide', () => {
    start();
    reply(0, pageOf([offer(1, { userId: 'me' })]));
    expect(ui.text()).toContain('Aucune offre disponible');
  });

  it('garde les offres affichées si la suite échoue, puis réessaie la même page', () => {
    start();
    reply(0, pageOf([offer(1)], 0, false));
    ui.click("Voir plus d'offres");
    http.expectOne(url(1)).flush('', { status: 503, statusText: 'KO' });
    fixture.detectChanges();
    expect(names()).toEqual(['Compétence 1']);
    expect(ui.root.querySelector('[role=alert]')!.textContent).toContain('indisponible');
    ui.click('Réessayer');
    reply(1, pageOf([offer(2)], 1));
    expect(names().length).toBe(2);
  });

  it('consulte une offre puis envoie skillId, et non offre.id, une seule fois', () => {
    start();
    reply(0, pageOf([offer(1), offer(2, { description: null })]));
    [...ui.root.querySelectorAll<HTMLButtonElement>('li button')][1].click();
    fixture.detectChanges();
    expect(ui.text()).toContain('Aucune description fournie.');
    ui.click('Choisir une autre offre');
    ui.click("Voir l'offre");
    expect(ui.text()).toContain('Description 1');

    const send = ui.button('Envoyer la demande')!;
    send.click();
    send.click();
    fixture.detectChanges();
    expect(send.disabled).toBe(true);
    expect(ui.button('Fermer')!.disabled).toBe(true);
    const call = http.expectOne('/api/exchanges');
    expect(call.request.method).toBe('POST');
    expect(call.request.body).toEqual({ receiverKeycloakId: 'teacher', skillId: 71 });
    call.flush(pending, { status: 201, statusText: 'Created' });
    expect(created).toEqual([pending]);
  });

  it('ouvre directement la confirmation d’une offre fournie, sans lire la liste', () => {
    start(offer(1));
    expect(ui.button('Envoyer la demande')).toBeDefined();
    expect(ui.button('Choisir une autre offre')).toBeUndefined();
  });

  it('refuse une offre fournie qui est la mienne ou inactive', () => {
    start(offer(1, { userId: 'me' }));
    expect(ui.text()).toContain("C'est ta propre offre");
    expect(ui.button('Envoyer la demande')).toBeUndefined();
    start(offer(1, { active: false }));
    expect(ui.text()).toContain("n'est plus disponible");
    expect(ui.button('Envoyer la demande')).toBeUndefined();
  });

  const failures: [number, unknown, string, number][] = [
    [400, { error: 'La compétence n’existe pas' }, 'La compétence n’existe pas.', 0],
    [401, '', 'session a expiré', 0],
    [403, '', "pas autorisé", 0],
    [503, 'Skill Service est temporairement indisponible', "n'a pas été envoyée", 0],
    [500, '', 'Vérifie tes demandes', 1],
    [504, '', 'Vérifie tes demandes', 1],
  ];
  for (const [status, body, message, refreshes] of failures) {
    it(`explique l’erreur ${status} et garde l’offre choisie`, () => {
      start(offer(1));
      ui.click('Envoyer la demande');
      http.expectOne('/api/exchanges').flush(body as string, { status, statusText: 'KO' });
      fixture.detectChanges();
      expect(ui.root.querySelector('[role=alert]')!.textContent).toContain(message);
      expect(ui.button('Envoyer la demande')!.disabled).toBe(false);
      expect(outdated).toBe(refreshes);
      expect(created).toEqual([]);
    });
  }
});

describe('Nouvelle demande depuis Mes échanges', () => {
  it('crée la demande puis actualise la liste et les statistiques', () => {
    TestBed.configureTestingModule({ imports: [ExchangePage], providers });
    const fixture = TestBed.createComponent(ExchangePage);
    const http = TestBed.inject(HttpTestingController);
    const ui = tools(fixture);
    const load = (exchanges: Exchange[]) => {
      http.expectOne('/api/exchanges/statistics/my').flush({ totalExchanges: exchanges.length, pending: exchanges.length,
        accepted: 0, rejected: 0, cancelled: 0, completed: 0, completionRate: 0 });
      http.expectOne('/api/exchanges/partners').flush([]);
      http.expectOne('/api/exchanges/my').flush(exchanges);
      fixture.detectChanges();
    };
    fixture.detectChanges();
    load([]);
    ui.click('Reçus');

    ui.click('+ Nouvelle demande');
    http.expectOne(url(0)).flush(pageOf([offer(1)]));
    fixture.detectChanges();
    ui.click('Fermer');
    expect(ui.root.querySelector('app-exchange-request')).toBeNull();

    ui.click('+ Nouvelle demande');
    http.expectOne(url(0)).flush(pageOf([offer(1)]));
    fixture.detectChanges();
    ui.click("Voir l'offre");
    ui.click('Envoyer la demande');
    http.expectOne('/api/exchanges').flush(pending);
    load([pending]);
    http.expectOne('/api/skills/71').flush({ id: 71, name: 'Compétence 1', description: null, categoryName: 'Arts' });
    fixture.detectChanges();

    expect(ui.root.querySelector('app-exchange-request')).toBeNull();
    expect(ui.root.querySelector('.notice')!.textContent).toContain('Demande envoyée');
    expect(ui.root.querySelectorAll('.exchange').length).toBe(1);
    expect(ui.root.querySelector('.statistics')!.textContent).toMatch(/En attente\s*1/);
    http.verify();
  });
});
