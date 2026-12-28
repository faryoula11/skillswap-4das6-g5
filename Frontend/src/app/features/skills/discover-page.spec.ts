import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService, UserProfile } from '../../core/auth/auth.service';
import { DiscoverPage } from './discover-page';

describe('DiscoverPage (/decouvrir)', () => {
  let http: HttpTestingController;
  const userSignal = signal<UserProfile | null>(null);

  beforeEach(async () => {
    userSignal.set(null);
    await TestBed.configureTestingModule({
      imports: [DiscoverPage],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: AuthService,
          useValue: {
            user: userSignal.asReadonly(),
            authenticated: () => userSignal() !== null,
            hasRole: (role: string) => userSignal()?.roles.includes(role) ?? false,
            login: () => Promise.resolve(),
          },
        },
      ],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    // Les noms des membres sont demandés à l'annuaire de skill-service (affichés à la place des identifiants).
    http.match(r => r.url === '/api/user-skills/members').forEach(r => r.flush([]));
    http.verify();
  });

  it('charge le catalogue public, les catégories et le radar marché', () => {
    const fixture = TestBed.createComponent(DiscoverPage);
    fixture.detectChanges();

    http.expectOne('/api/categories').flush([
      { id: 1, name: 'Développement Web', description: 'Web', skillsCount: 2 },
    ]);
    http.expectOne('/api/skills?page=0&size=9').flush({
      content: [
        {
          id: 1,
          name: 'Spring Boot',
          description: 'Microservices Java',
          categoryId: 1,
          categoryName: 'Développement Web',
          averageRating: 4.8,
          ratingCount: 5,
        },
      ],
      page: 0,
      size: 9,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    });
    http.expectOne('/api/skills/market-radar').flush({
      totalSkillsAnalyzed: 1,
      criticalShortagesCount: 1,
      highDemandCount: 0,
      balancedCount: 0,
      saturatedCount: 0,
      skills: [
        {
          skillId: 1,
          skillName: 'Spring Boot',
          categoryName: 'Développement Web',
          offeredCount: 0,
          wantedCount: 3,
          expertMentorsCount: 0,
          tensionIndex: 6,
          pedagogicalRarityScore: 100,
          pedagogicalRarityLabel: 'Très rare',
          marketStatus: 'PENURIE_CRITIQUE',
          suggestedCreditMultiplier: 1.5,
          recommendation: '3 membre(s) veulent l\'apprendre et aucun mentor ne la propose encore.',
        },
      ],
    });

    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Spring Boot');
    expect(el.textContent).toContain('4.8');
    expect(el.textContent).toContain('Développement Web');

    fixture.componentInstance.selectTab('radar');
    http.expectOne('/api/skills/market-radar').flush({
      totalSkillsAnalyzed: 2,
      criticalShortagesCount: 1,
      highDemandCount: 1,
      balancedCount: 0,
      saturatedCount: 0,
      skills: [
        {
          skillId: 1,
          skillName: 'Spring Boot',
          categoryName: 'Développement Web',
          offeredCount: 0,
          wantedCount: 3,
          expertMentorsCount: 0,
          tensionIndex: 6,
          pedagogicalRarityScore: 100,
          pedagogicalRarityLabel: 'Très rare',
          marketStatus: 'PENURIE_CRITIQUE',
          suggestedCreditMultiplier: 1.5,
          recommendation: '3 membre(s) veulent l\'apprendre et aucun mentor ne la propose encore.',
        },
        {
          skillId: 2,
          skillName: 'Angular',
          categoryName: 'Développement Web',
          offeredCount: 2,
          wantedCount: 3,
          expertMentorsCount: 1,
          tensionIndex: 1.5,
          pedagogicalRarityScore: 60,
          pedagogicalRarityLabel: 'Rare',
          marketStatus: 'HAUTE_DEMANDE',
          suggestedCreditMultiplier: 1.25,
          recommendation: '3 membres veulent l\'apprendre pour 2 mentor(s).',
        },
      ],
    });
    fixture.detectChanges();
    expect(el.textContent).toContain('Priorité mentors');
    expect(el.textContent).toContain('Mentors recherchés');
    expect(el.textContent).not.toContain('Bonus 1.5x');
  });

  it('permet de basculer un parrainage (endorsement / retrait) dans Top Mentors', () => {
    userSignal.set({
      id: 'amal-uuid',
      username: 'amal',
      fullName: 'Amal Jemli',
      email: 'amal@skillswap.local',
      initials: 'AJ',
      roles: ['USER', 'ADMIN'],
    });

    const fixture = TestBed.createComponent(DiscoverPage);
    fixture.detectChanges();

    http.expectOne('/api/categories').flush([]);
    http.expectOne('/api/skills?page=0&size=9').flush({
      content: [],
      page: 0,
      size: 9,
      totalElements: 0,
      totalPages: 0,
      first: true,
      last: true,
    });
    http.expectOne('/api/skills/market-radar').flush({
      totalSkillsAnalyzed: 0,
      criticalShortagesCount: 0,
      highDemandCount: 0,
      balancedCount: 0,
      saturatedCount: 0,
      skills: [],
    });

    fixture.componentInstance.selectTab('mentors');
    fixture.detectChanges();

    http.expectOne('/api/skills?page=0&size=100').flush({
      content: [{ id: 1, name: 'Spring Boot', description: '', categoryId: 1, categoryName: 'Web' }],
      page: 0,
      size: 100,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    });
    http.expectOne('/api/user-skills/top-mentors?limit=15').flush([
      {
        userSkillId: 42,
        mentorUserId: 'teacher-uuid',
        skillId: 1,
        skillName: 'Docker',
        categoryName: 'Web',
        level: 'EXPERT',
        endorsementCount: 2,
        mentorBadge: 'CONFIRME',
        mentorBadgeLabel: 'Mentor confirmé',
        endorsedByMe: true,
      },
    ]);

    fixture.detectChanges();
    expect(fixture.componentInstance.isEndorsed(42)).toBe(true);
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Recommandé · Retirer');

    // Clic pour retirer l'endorsement -> DELETE /api/user-skills/42/endorse
    fixture.componentInstance.endorseMentor(42);
    const delReq = http.expectOne('/api/user-skills/42/endorse');
    expect(delReq.request.method).toBe('DELETE');
    delReq.flush(null);

    http.expectOne('/api/user-skills/top-mentors?limit=15').flush([
      {
        userSkillId: 42,
        mentorUserId: 'teacher-uuid',
        skillId: 1,
        skillName: 'Docker',
        categoryName: 'Web',
        level: 'EXPERT',
        endorsementCount: 1,
        mentorBadge: 'CONFIRME',
        mentorBadgeLabel: 'Mentor confirmé',
        endorsedByMe: false,
      },
    ]);

    fixture.detectChanges();
    expect(fixture.componentInstance.isEndorsed(42)).toBe(false);
  });

  it('affiche le parcours de prérequis (SkillPath) lorsqu’on inspecte une compétence', () => {
    const fixture = TestBed.createComponent(DiscoverPage);
    fixture.detectChanges();

    http.expectOne('/api/categories').flush([]);
    http.expectOne('/api/skills?page=0&size=9').flush({
      content: [
        { id: 6, name: 'Machine Learning', description: 'IA', categoryId: 2, categoryName: 'Data & IA' },
      ],
      page: 0,
      size: 9,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    });
    http.expectOne('/api/skills/market-radar').flush({
      totalSkillsAnalyzed: 0,
      criticalShortagesCount: 0,
      highDemandCount: 0,
      balancedCount: 0,
      saturatedCount: 0,
      skills: [],
    });

    fixture.componentInstance.inspectSkillMentors({
      id: 6,
      name: 'Machine Learning',
      description: 'IA',
      categoryId: 2,
      categoryName: 'Data & IA',
    });

    http.expectOne('/api/skills/6/path').flush({
      skillId: 6,
      skillName: 'Machine Learning',
      categoryName: 'Data & IA',
      totalPrerequisites: 1,
      masteredPrerequisites: 0,
      readinessPercent: 0,
      readinessMessage: '1 étape(s) conseillée(s) avant de te lancer.',
      prerequisites: [
        {
          stepOrder: 1,
          skillId: 5,
          skillName: 'Python Data Science',
          categoryName: 'Data & IA',
          reason: 'Bases Python & Pandas',
          mandatory: true,
          alreadyMastered: false,
        },
      ],
      nextSkills: [],
    });

    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Parcours conseillé');
    expect(el.textContent).toContain('Python Data Science');
    expect(el.textContent).toContain('Indispensable');
  });
});
