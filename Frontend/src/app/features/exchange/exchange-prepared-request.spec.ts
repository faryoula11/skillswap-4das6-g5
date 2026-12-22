import { Location } from '@angular/common';
import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, TestRequest, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { ExchangePage } from './exchange-page';
import { PREPARED_REQUEST, SkillOffer, preparedRequestFrom, preparedRequestState } from './exchange.models';
import { errorMessage } from './exchange.service';

const offer = (overrides: Partial<SkillOffer> = {}): SkillOffer => ({
  id: 31, userId: 'teacher', skillId: 4, skillName: 'Docker', categoryName: 'DevOps', type: 'OFFERED',
  level: 'EXPERT', description: 'Conteneurs et images', active: true, ...overrides,
});
const offers = (...content: SkillOffer[]) => ({ content, page: 0, size: 10, totalElements: content.length, totalPages: 1, last: true });

describe('preparedRequestFrom', () => {
  it('lit une demande bien formée et ignore le reste', () => {
    expect(preparedRequestFrom({ teacherId: 'teacher', skillId: 4 })).toEqual({ teacherId: 'teacher', skillId: 4 });
    expect(preparedRequestState('teacher', 4)).toEqual({ [PREPARED_REQUEST]: { teacherId: 'teacher', skillId: 4 } });
    for (const value of [null, 'x', {}, { teacherId: '', skillId: 4 }, { teacherId: ' ', skillId: 4 }, { teacherId: 'teacher', skillId: '4' },
      { teacherId: 'teacher', skillId: 0 }, { teacherId: 'teacher', skillId: 1.5 }, { teacherId: 7, skillId: 4 }, { teacherId: 'x'.repeat(65), skillId: 4 }]) {
      expect(preparedRequestFrom(value)).toBeNull();
    }
  });
});

describe('ExchangePage : demande préparée depuis « Pour toi »', () => {
  let fixture: ComponentFixture<ExchangePage>;
  let http: HttpTestingController;
  const page = () => fixture.nativeElement as HTMLElement;
  const notice = () => page().querySelector('.notice p')?.textContent?.trim();
  const text = (selector: string) => page().querySelector(selector)?.textContent?.replace(/\s+/g, ' ').trim() ?? '';
  const button = (label: string) => [...page().querySelectorAll('button')].find(b => b.textContent?.trim() === label);
  const offerRequests = () => http.match(request => request.url === '/api/user-skills');
  const posts = () => http.match(request => request.method === 'POST');

  /** Ouvre la page comme après un clic sur « Demander un échange » (état de navigation déjà en place). */
  const historyState = () => TestBed.inject(Location).getState();
  const open = (state: unknown) => {
    TestBed.configureTestingModule({
      imports: [ExchangePage],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: AuthService, useValue: { user: signal({ id: 'me' }) } }],
    });
    // TestBed simule l'historique du navigateur : l'état y est posé comme le ferait le routeur
    TestBed.inject(Location).replaceState('/mes-echanges', '', state);
    fixture = TestBed.createComponent(ExchangePage);
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
    http.expectOne('/api/exchanges/statistics/my').flush({ totalExchanges: 0, pending: 0, accepted: 0, rejected: 0, cancelled: 0, completed: 0, completionRate: 0 });
    http.expectOne('/api/exchanges/partners').flush([]);
    http.expectOne('/api/exchanges/my').flush([]);
  };
  const prepared = (teacherId = 'teacher', skillId = 4) => ({ navigationId: 3, ...preparedRequestState(teacherId, skillId) });
  const answerOffer = (respond: (request: TestRequest) => void) => {
    const request = http.expectOne(r => r.url === '/api/user-skills');
    expect(request.request.params.keys().map(key => `${key}=${request.request.params.get(key)}`))
      .toEqual(['userId=teacher', 'skillId=4', 'type=OFFERED', 'page=0', 'size=10']);
    respond(request);
    fixture.detectChanges();
  };

  it("ouvre la confirmation préremplie après vérification, sans rien envoyer avant le clic", () => {
    open(prepared());
    // L'état est retiré aussitôt, l'identifiant de navigation d'Angular est conservé
    expect(historyState()).toEqual({ navigationId: 3 });
    expect(text('app-exchange-state')).toContain("Vérification de l'offre du formateur");

    answerOffer(request => request.flush(offers(offer({ id: 30, active: false }), offer())));
    expect(text('app-exchange-request')).toContain('Docker');
    expect(text('app-exchange-request')).toContain('Envoyer cette demande ?');
    expect(button('Choisir une autre offre')).toBeUndefined();
    expect(posts()).toEqual([]);

    button('Envoyer la demande')!.click();
    const sent = http.expectOne({ method: 'POST', url: '/api/exchanges' });
    expect(sent.request.body).toEqual({ receiverKeycloakId: 'teacher', skillId: 4 });
    sent.flush({ id: 9, skillId: 4, status: 'PENDING', createdAt: '2026-12-21T10:00:00', completedAt: null,
      requesterKeycloakId: 'me', receiverKeycloakId: 'teacher' });
    http.match(() => true).forEach(request => request.flush(request.request.url.endsWith('statistics/my') ? {} : []));
    fixture.detectChanges();
    expect(page().querySelector('app-exchange-request')).toBeNull();
    expect(text('.notice')).toContain('Demande envoyée');
  });

  it('affiche le refus du backend pour une demande en double', () => {
    open(prepared());
    answerOffer(request => request.flush(offers(offer())));
    button('Envoyer la demande')!.click();
    http.expectOne({ method: 'POST', url: '/api/exchanges' })
      .flush({ error: 'Une demande active existe déjà pour cette compétence' }, { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();
    expect(text('app-exchange-request .field-error')).toBe('Une demande active existe déjà pour cette compétence.');
  });

  for (const [label, content] of [
    ['inactive', [offer({ active: false })]],
    ['absente', []],
    ["d'un autre formateur ou d'une autre compétence", [offer({ userId: 'other' }), offer({ skillId: 5 })]],
  ] as const) {
    it(`n'ouvre pas le formulaire pour une offre ${label}`, () => {
      open(prepared());
      answerOffer(request => request.flush(offers(...content)));
      expect(page().querySelector('app-exchange-request')).toBeNull();
      expect(notice()).toBe('Ce formateur ne propose plus cette compétence.');
    });
  }

  it("refuse sa propre offre", () => {
    open(prepared('me'));
    const request = http.expectOne(r => r.url === '/api/user-skills');
    request.flush(offers(offer({ userId: 'me' })));
    fixture.detectChanges();
    expect(page().querySelector('app-exchange-request')).toBeNull();
    expect(notice()).toBe("C'est ta propre offre : tu ne peux pas la demander.");
  });

  it('explique une panne de skill-service', () => {
    open(prepared());
    answerOffer(request => request.flush('', { status: 503, statusText: 'KO' }));
    expect(page().querySelector('app-exchange-request')).toBeNull();
    expect(page().textContent).not.toContain("Vérification de l'offre du formateur");
    expect(notice()).toBe(errorMessage(new HttpErrorResponse({ status: 503 })));
  });

  it('ignore un état mal formé, et ne fait rien sans état', () => {
    open({ navigationId: 3, [PREPARED_REQUEST]: { teacherId: 'teacher', skillId: 'x' } });
    expect(historyState()).toEqual({ navigationId: 3 });
    expect(offerRequests()).toEqual([]);
    expect(page().querySelector('app-exchange-request')).toBeNull();
    expect(page().querySelector('.notice')).toBeNull();
  });

  it('ne rouvre pas le formulaire après un rafraîchissement', () => {
    open(prepared());
    answerOffer(request => request.flush(offers(offer())));
    // Rafraîchissement : la page est recréée avec l'état restant de l'historique
    const remaining = historyState();
    TestBed.resetTestingModule();
    open(remaining);
    expect(offerRequests()).toEqual([]);
    expect(page().querySelector('app-exchange-request')).toBeNull();
  });

  it('« + Nouvelle demande » repart de la liste des offres, sans la présélection', () => {
    open(prepared());
    answerOffer(request => request.flush(offers(offer())));
    button('Fermer')!.click();
    fixture.detectChanges();
    button('+ Nouvelle demande')!.click();
    fixture.detectChanges();
    http.expectOne(r => r.url === '/api/user-skills' && !r.params.has('userId')).flush(offers());
    fixture.detectChanges();
    expect(text('app-exchange-request')).not.toContain('Envoyer cette demande ?');
  });
});
