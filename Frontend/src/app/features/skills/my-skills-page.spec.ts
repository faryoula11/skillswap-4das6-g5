import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService, UserProfile } from '../../core/auth/auth.service';
import { MySkillsPage } from './my-skills-page';

describe('MySkillsPage (/mes-competences)', () => {
  let http: HttpTestingController;
  const userSignal = signal<UserProfile | null>({
    id: 'amal-uuid',
    username: 'amal',
    fullName: 'Amal Jemli',
    email: 'amal@esprit.tn',
    initials: 'AJ',
    roles: ['USER'],
  });

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [MySkillsPage],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: AuthService,
          useValue: {
            user: userSignal.asReadonly(),
            authenticated: () => true,
            hasRole: () => false,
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

  it('affiche les compétences déclarées et les cercles d’échange 3-Way', () => {
    const fixture = TestBed.createComponent(MySkillsPage);
    fixture.detectChanges();

    http.expectOne('/api/skills?page=0&size=100').flush({
      content: [{ id: 1, name: 'Spring Boot', description: 'Java', categoryId: 1, categoryName: 'Web' }],
      page: 0,
      size: 100,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    });
    http.expectOne('/api/user-skills/me').flush([
      {
        id: 10,
        userId: 'amal-uuid',
        skillId: 1,
        skillName: 'Spring Boot',
        categoryName: 'Développement Web',
        type: 'OFFERED',
        level: 'EXPERT',
        description: 'Microservices',
        active: true,
        createdAt: '2026-12-20T10:00:00Z',
        endorsementCount: 3,
        mentorBadge: 'MENTOR_VERIFIE',
      },
    ]);
    http.expectOne('/api/user-skills/swap-circles?maxCircles=10').flush({
      userId: 'amal-uuid',
      directMatchesCount: 0,
      triangularCirclesCount: 1,
      directMatches: [],
      triangularCircles: [
        {
          circleType: 'TRIANGULAR_3_WAY',
          compatibilityScore: 92,
          summary: 'amal -> molka -> feryel -> amal',
          hops: [
            {
              fromUserId: 'amal-uuid',
              toUserId: 'molka-uuid',
              mentorUserSkillId: 10,
              skillId: 1,
              skillName: 'Spring Boot',
              categoryName: 'Web',
              mentorLevel: 'EXPERT',
              learnerTargetLevel: 'BEGINNER',
              mentorBadge: 'MENTOR_VERIFIE',
            },
          ],
        },
      ],
    });
    http.expectOne('/api/user-skills/me/stale?days=90').flush({
      thresholdDays: 90,
      totalActiveOffered: 1,
      staleCount: 1,
      agingCount: 0,
      freshCount: 0,
      offers: [
        {
          userSkillId: 10,
          userId: 'amal-uuid',
          skillId: 1,
          skillName: 'Spring Boot',
          categoryName: 'Développement Web',
          level: 'EXPERT',
          lastUpdatedAt: '2026-08-01T10:00:00Z',
          daysSinceUpdate: 120,
          endorsementCount: 3,
          freshnessStatus: 'STALE',
          freshnessLabel: 'Inactive — à actualiser ou archiver',
          suggestedAction: 'Confirme ta disponibilité.',
        },
      ],
    });

    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Spring Boot');
    expect(el.textContent).toContain('Mentor vérifié');
    expect(el.textContent).toContain('il y a 120 j');

    // Confirmer la disponibilité -> PATCH /api/user-skills/10/refresh
    fixture.componentInstance.refreshOffer(10, 'Spring Boot');
    const patchReq = http.expectOne('/api/user-skills/10/refresh');
    expect(patchReq.request.method).toBe('PATCH');
    patchReq.flush({
      id: 10,
      userId: 'amal-uuid',
      skillId: 1,
      skillName: 'Spring Boot',
      categoryName: 'Développement Web',
      type: 'OFFERED',
      level: 'EXPERT',
      description: 'Microservices',
      active: true,
      createdAt: '2026-12-20T10:00:00Z',
      endorsementCount: 3,
      mentorBadge: 'MENTOR_VERIFIE',
    });
    http.expectOne('/api/user-skills/me').flush([]);
    http.expectOne('/api/user-skills/me/stale?days=90').flush({
      thresholdDays: 90,
      totalActiveOffered: 1,
      staleCount: 0,
      agingCount: 0,
      freshCount: 1,
      offers: [],
    });

    fixture.componentInstance.selectTab('circles');
    http.expectOne('/api/user-skills/swap-circles?maxCircles=10').flush({
      userId: 'amal-uuid',
      directMatchesCount: 0,
      triangularCirclesCount: 1,
      directMatches: [],
      triangularCircles: [
        {
          circleType: 'TRIANGULAR_3_WAY',
          compatibilityScore: 92,
          summary: 'amal -> molka -> feryel -> amal',
          hops: [
            {
              fromUserId: 'amal-uuid',
              toUserId: 'molka-uuid',
              mentorUserSkillId: 10,
              skillId: 1,
              skillName: 'Spring Boot',
              categoryName: 'Web',
              mentorLevel: 'EXPERT',
              learnerTargetLevel: 'BEGINNER',
              mentorBadge: 'MENTOR_VERIFIE',
            },
          ],
        },
      ],
    });
    fixture.detectChanges();
    expect(el.textContent).toContain('Compatibilité 92%');

    // Simulateur "Et si... ?" (What-If) en lecture seule
    fixture.componentInstance.simSkillId.set(1);
    fixture.componentInstance.simType.set('OFFERED');
    fixture.componentInstance.simLevel.set('EXPERT');
    fixture.componentInstance.runSimulation();
    const simReq = http.expectOne('/api/user-skills/swap-circles/simulate?skillId=1&type=OFFERED&level=EXPERT&maxCircles=10');
    expect(simReq.request.method).toBe('GET');
    simReq.flush({
      skillId: 1,
      skillName: 'Spring Boot',
      categoryName: 'Développement Web',
      simulatedType: 'OFFERED',
      simulatedLevel: 'EXPERT',
      alreadyDeclared: false,
      oppositeTypeConflict: false,
      message: 'En proposant Spring Boot, tu débloquerais +2 nouveaux cercles.',
      currentTotalCircles: 1,
      simulatedTotalCircles: 3,
      newlyUnlockedCount: 2,
      bestNewCompatibilityScore: 95,
      newlyUnlockedDirectMatches: [],
      newlyUnlockedTriangularCircles: [],
    });
    fixture.detectChanges();
    expect(el.textContent).toContain('En proposant Spring Boot');
  });
});
