import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Type } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { createAwardPdf } from './award-pdf';
import { CertificateVerify } from './certificate-verify';
import { LearningPage } from './learning-page';
import { Attempt, Certificate, Quiz, canRequestCertificate } from './learning.models';
import { linkedInPostUrl, linkedInProfileUrl } from './linkedin';
import { learningError } from './learning.service';

const pageOf = <T>(content: T[], totalPages = 1) => ({ content, page: 0, size: 12, totalElements: content.length, totalPages });
const problem = (status: number, body: object) => new HttpErrorResponse({ status, error: body });

const summary = { id: 1, skillId: 7, title: 'Bases de Java', status: 'PUBLISHED', passingScore: 70, questionCount: 1 };
const attempt: Attempt = { id: 5, quizId: 1, skillId: 7, score: 100, passed: true, takenAt: '2026-12-20T10:00:00Z' };
const badge = { id: 1, code: 'GOLD', name: 'Badge Or', description: null, minScore: 95 };
const certificate: Certificate = {
  id: 3, code: 'LRN-2026-ABCDEF', skillId: 7, skillName: null, attemptId: 5, exchangeId: 9, score: 100, badgeCode: 'GOLD',
  status: 'VALID', issuedAt: '2026-12-20T11:00:00Z', revokedAt: null, revocationReason: null,
};

describe('règles learning', () => {
  it('propose le certificat après une réussite, sauf si la compétence en a déjà un valide', () => {
    expect(canRequestCertificate(attempt, [])).toBe(true);
    expect(canRequestCertificate({ ...attempt, passed: false }, [])).toBe(false);
    expect(canRequestCertificate(attempt, [certificate])).toBe(false);
    expect(canRequestCertificate(attempt, [{ ...certificate, status: 'REVOKED' }])).toBe(true);
  });
  it('affiche la raison donnée par le backend', () => {
    expect(learningError(problem(409, { detail: 'Nombre maximal de tentatives atteint (3).' }))).toContain('Nombre maximal');
    expect(learningError(problem(400, { detail: 'x', errors: { title: 'Le titre est obligatoire' } }))).toBe('Le titre est obligatoire');
    expect(learningError(problem(500, { detail: 'NullPointerException' }))).toContain('indisponible');
  });
});

describe('partage', () => {
  const params = (url: string) => new URL(url).searchParams;

  it('préremplit la certification LinkedIn, sans lien tant que le site est local', () => {
    const local = linkedInProfileUrl(certificate, 'Java', 'http://localhost:4200/certificat/LRN-2026-ABCDEF');
    expect(params(local).get('certId')).toBe('LRN-2026-ABCDEF');
    expect(params(local).get('issueMonth')).toBe('12');
    expect(params(local).has('certUrl')).toBe(false);
    const online = 'https://skillswap.example/certificat/LRN-2026-ABCDEF';
    expect(params(linkedInProfileUrl(certificate, 'Java', online)).get('certUrl')).toBe(online);
  });
  it('garde le texte du post intact', () => {
    const text = 'Badge « Or » & 100 %\n#SkillSwap';
    expect(params(linkedInPostUrl(text)).get('text')).toBe(text);
  });
  it('crée une page PDF avec le lien de vérification', async () => {
    const url = 'https://skillswap.example/certificat/X';
    const pdf = await createAwardPdf({
      kind: 'certificate', holder: 'Lina Test', skill: 'Java', details: [{ label: 'Code', value: 'X' }], verifyUrl: url,
    });
    expect(pdf.getNumberOfPages()).toBe(1);
    expect(pdf.output()).toContain('Lina Test');
    expect(pdf.output()).toContain(url);
  });
});

describe('écrans learning', () => {
  let fixture: ComponentFixture<unknown>;
  let http: HttpTestingController;
  const page = () => fixture.nativeElement as HTMLElement;
  const text = () => page().textContent!.replace(/\s+/g, ' ');
  const button = (label: string) => [...page().querySelectorAll('button')].find(item => item.textContent?.trim() === label);
  const click = (label: string) => {
    button(label)!.click();
    fixture.detectChanges();
  };
  const type = (selector: string, value: string) => {
    const field = page().querySelector<HTMLInputElement>(selector)!;
    field.value = value;
    field.dispatchEvent(new Event('input'));
  };
  const flush = (url: string, body: unknown) => {
    http.match(request => request.url === url).forEach(request => request.flush(body as object));
    fixture.detectChanges();
  };

  function create(component: Type<unknown>, { admin = false, code = null as string | null } = {}): void {
    TestBed.configureTestingModule({
      imports: [component],
      providers: [
        provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: AuthService, useValue: { user: () => ({ id: 'me', fullName: 'Lina Test', username: 'learner' }), hasRole: (role: string) => admin && role === 'ADMIN' } },
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap(code ? { code } : {}) } } },
      ],
    });
    fixture = TestBed.createComponent(component);
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
  }
  function loadPage(attempts: Attempt[] = [], certificates: Certificate[] = []): void {
    flush('/api/quizzes', pageOf([summary]));
    flush('/api/progress/me', []);
    flush('/api/attempts/me', pageOf(attempts));
    flush('/api/badges/me', []);
    flush('/api/badges', [badge]);
    flush('/api/certificates/me', certificates);
    flush('/api/skills', pageOf([{ id: 7, name: 'Java', description: null, categoryName: null }]));
  }

  it('liste les quiz publiés et cache la gestion aux non-administrateurs', () => {
    create(LearningPage);
    const quizzes = http.expectOne(request => request.url === '/api/quizzes');
    expect(quizzes.request.params.get('status')).toBe('PUBLISHED');
    quizzes.flush(pageOf([summary]));
    loadPage();
    expect(text()).toContain('Bases de Java');
    expect(text()).toContain('1 question · seuil 70 %');
    expect(page().querySelector('.quiz .badge')?.textContent).toBe('Java');
    expect(button('Gestion')).toBeUndefined();
  });

  it('affiche les quiz même si skill-service est arrêté', () => {
    create(LearningPage);
    http.expectOne(request => request.url === '/api/skills').flush(null, { status: 503, statusText: 'KO' });
    loadPage();
    expect(text()).toContain('Compétence n° 7');
  });

  it("passe un quiz lié à un échange, montre le résultat et demande le certificat", () => {
    create(LearningPage);
    loadPage();
    click('Passer le quiz');
    http.expectOne('/api/quizzes/1/take').flush({
      id: 1, skillId: 7, title: 'Bases de Java', description: null, passingScore: 70,
      questions: [{ id: 3, content: 'Que signifie JVM ?', points: 1, options: [{ id: 5, label: 'Java Virtual Machine' }, { id: 6, label: 'Autre' }] }],
    });
    http.expectOne('/api/exchanges/my').flush([
      { id: 9, skillId: 7, status: 'COMPLETED', completedAt: null, requesterKeycloakId: 'me' },
      { id: 10, skillId: 7, status: 'PENDING', requesterKeycloakId: 'me' },
      { id: 11, skillId: 8, status: 'COMPLETED', requesterKeycloakId: 'me' },
      { id: 12, skillId: 7, status: 'COMPLETED', requesterKeycloakId: 'other', receiverKeycloakId: 'me' },
    ]);
    fixture.detectChanges();
    const select = page().querySelector<HTMLSelectElement>('#exchange')!;
    expect([...select.options].map(({ value }) => value)).toEqual(['', '9']);
    expect(button('Valider mes réponses')!.disabled).toBe(true);

    select.value = '9';
    select.dispatchEvent(new Event('change'));
    page().querySelector<HTMLInputElement>('.option input')!.click();
    fixture.detectChanges();
    click('Valider mes réponses');
    const sent = http.expectOne('/api/quizzes/1/attempts');
    expect(sent.request.body).toEqual({ exchangeId: 9, answers: [{ questionId: 3, selectedOptionIds: [5] }] });
    sent.flush({
      attemptId: 5, quizId: 1, skillId: 7, score: 100, passed: true, passingScore: 70, correctAnswers: 1, totalQuestions: 1,
      badge, results: [{ questionId: 3, correct: true }],
    });
    fixture.detectChanges();
    expect(text()).toContain('Quiz réussi !');
    expect(text()).toContain('Badge Or');

    click('Obtenir mon certificat');
    const request = http.expectOne('/api/certificates');
    expect(request.request.body).toEqual({ attemptId: 5 });
    request.flush(certificate);
    flush('/api/certificates/me', [certificate]);
    expect(text()).toContain('Certificat délivré : LRN-2026-ABCDEF');
    expect(page().querySelector('a[href="/certificat/LRN-2026-ABCDEF"]')).not.toBeNull();
  });

  it('montre le refus du backend et garde les réponses', () => {
    create(LearningPage);
    loadPage();
    click('Passer le quiz');
    http.expectOne('/api/quizzes/1/take').flush({
      id: 1, skillId: 7, title: 'Bases de Java', description: null, passingScore: 70,
      questions: [{ id: 3, content: 'Q', points: 1, options: [{ id: 5, label: 'A' }, { id: 6, label: 'B' }] }],
    });
    http.expectOne('/api/exchanges/my').flush(null, { status: 404, statusText: 'KO' });
    fixture.detectChanges();
    expect(page().querySelector<HTMLInputElement>('#exchange')!.type).toBe('number');
    page().querySelector<HTMLInputElement>('.option input')!.click();
    fixture.detectChanges();
    click('Valider mes réponses');
    http.expectOne('/api/quizzes/1/attempts').flush({ detail: 'Nombre maximal de tentatives atteint (3).' }, { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();
    expect(page().querySelector('[role=alert]')?.textContent).toContain('Nombre maximal');
    expect(page().querySelector<HTMLInputElement>('.option input')!.checked).toBe(true);
  });

  it("crée un quiz, refuse une question sans mauvaise réponse, puis publie", () => {
    create(LearningPage, { admin: true });
    loadPage();
    click('Gestion');
    flush('/api/quizzes', pageOf([]));
    flush('/api/badges', [badge]);
    flush('/api/certificates', []);
    click('+ Nouveau quiz');
    type('#quiz-title', 'Docker');
    const skill = page().querySelector<HTMLSelectElement>('#quiz-skill')!;
    skill.selectedIndex = 1;
    skill.dispatchEvent(new Event('change'));
    click('Créer le brouillon');
    const created = http.expectOne(({ method, url }) => method === 'POST' && url === '/api/quizzes');
    expect(created.request.body).toEqual({ skillId: 7, title: 'Docker', description: null, passingScore: 70 });
    const quiz: Quiz = { id: 2, skillId: 7, title: 'Docker', description: null, passingScore: 70, status: 'DRAFT', questions: [] };
    created.flush(quiz);
    fixture.detectChanges();
    expect(button('Publier le quiz')!.disabled).toBe(true);

    type('#question-content', 'Une image ?');
    type('[aria-label="Réponse 1"]', 'Oui');
    type('[aria-label="Réponse 2"]', 'Non');
    const second = page().querySelector<HTMLInputElement>('[aria-label="Réponse 2 correcte"]')!;
    second.click();
    click('Enregistrer la question');
    expect(text()).toContain('au moins une bonne et une mauvaise réponse');
    http.expectNone('/api/quizzes/2/questions');
    second.click();
    click('Enregistrer la question');
    const question = http.expectOne('/api/quizzes/2/questions');
    expect(question.request.body).toEqual({ content: 'Une image ?', points: 1, options: [{ label: 'Oui', correct: true }, { label: 'Non', correct: false }] });
    const saved = { id: 4, content: 'Une image ?', points: 1, options: [{ id: 1, label: 'Oui', correct: true }, { id: 2, label: 'Non', correct: false }] };
    question.flush(saved);
    fixture.detectChanges();

    click('Publier le quiz');
    http.expectOne('/api/quizzes/2/publish').flush({ ...quiz, status: 'PUBLISHED', questions: [saved] });
    fixture.detectChanges();
    expect(text()).toContain('Quiz publié');
    expect(button('+ Ajouter une question')).toBeUndefined();
  });

  it('ne propose le PDF et LinkedIn que pour un certificat valide', () => {
    create(LearningPage);
    loadPage([], [certificate, { ...certificate, id: 4, code: 'LRN-2026-REVOKE', status: 'REVOKED' }]);
    click('Badges et certificats');
    expect(page().querySelectorAll('[aria-label^="Télécharger le PDF"]').length).toBe(1);
    const links = [...page().querySelectorAll<HTMLAnchorElement>('a[href^="https://www.linkedin.com/"]')];
    expect(links.length).toBe(2);
    expect(links.every(({ href }) => decodeURIComponent(href).includes('LRN-2026-ABCDEF'))).toBe(true);
  });

  it('vérifie un certificat depuis son lien, sans connexion', () => {
    create(CertificateVerify, { code: 'lrn-2026-abcdef' });
    http.expectOne('/api/certificates/verify/LRN-2026-ABCDEF').flush({ ...certificate, valid: false, status: 'REVOKED', revokedAt: '2026-12-21T10:00:00Z' });
    fixture.detectChanges();
    expect(text()).toContain('Certificat révoqué');
  });
  it('distingue un code inconnu', () => {
    create(CertificateVerify, { code: 'X' });
    http.expectOne('/api/certificates/verify/X').flush({ detail: 'Certificat X introuvable' }, { status: 404, statusText: 'KO' });
    fixture.detectChanges();
    expect(text()).toContain('Certificat introuvable');
  });
});
