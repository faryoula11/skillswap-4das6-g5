import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService, UserProfile } from '../../core/auth/auth.service';
import { ProfilePage } from './profile-page';

describe('ProfilePage (/profil)', () => {
  let http: HttpTestingController;
  const userSignal = signal<UserProfile | null>(null);
  let logoutCalls = 0;

  beforeEach(async () => {
    logoutCalls = 0;
    userSignal.set({
      id: 'dea2688d-6667-431f-b58e-b470b72b9169',
      username: 'amal',
      fullName: 'Amal Jemli',
      email: 'amal@skillswap.local',
      initials: 'AJ',
      roles: ['USER', 'ADMIN', 'credit_admin', 'offline_access', 'default-roles-skillswap'],
    });

    await TestBed.configureTestingModule({
      imports: [ProfilePage],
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
            logout: () => {
              logoutCalls++;
              return Promise.resolve();
            },
          },
        },
      ],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('affiche la fiche Keycloak (nom, rôles filtrés, UUID) et la synthèse multi-services', () => {
    const fixture = TestBed.createComponent(ProfilePage);
    fixture.detectChanges();

    http.expectOne('/api/user-skills/me').flush([
      {
        id: 3,
        userId: 'dea2688d-6667-431f-b58e-b470b72b9169',
        skillId: 1,
        skillName: 'Spring Boot',
        categoryName: 'Développement Web',
        type: 'OFFERED',
        level: 'EXPERT',
        description: null,
        active: true,
        createdAt: '2026-12-21T10:00:00Z',
        endorsementCount: 2,
        mentorBadge: 'CONFIRME',
      },
      {
        id: 4,
        userId: 'dea2688d-6667-431f-b58e-b470b72b9169',
        skillId: 4,
        skillName: 'Docker',
        categoryName: 'Développement Web',
        type: 'WANTED',
        level: 'INTERMEDIATE',
        description: null,
        active: true,
        createdAt: '2026-12-21T10:00:00Z',
      },
    ]);
    http.expectOne('/api/user-skills/swap-circles?maxCircles=10').flush({
      userId: 'dea2688d-6667-431f-b58e-b470b72b9169',
      directMatchesCount: 0,
      triangularCirclesCount: 1,
      directMatches: [],
      triangularCircles: [],
    });
    http.expectOne('/api/credits/me').flush({ balance: 3.0, totalEarned: 3.0, totalSpent: 0 });
    http.expectOne('/api/exchanges/statistics/my').flush({ totalExchanges: 4, completed: 3, completionRate: 75 });
    http.expectOne('/api/badges/me').flush([{ id: 1 }]);
    http.expectOne('/api/reviews/user/dea2688d-6667-431f-b58e-b470b72b9169/average').flush(4.7);

    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;

    expect(el.textContent).toContain('Amal Jemli');
    expect(el.textContent).toContain('@amal');
    expect(el.textContent).toContain('amal@skillswap.local');
    expect(el.textContent).toContain('dea2688d-6667-431f-b58e-b470b72b9169');
    expect(el.textContent).toContain('Administrateur');
    expect(el.textContent).toContain('Membre SkillSwap');
    expect(el.textContent).not.toContain('offline_access');
    expect(el.textContent).toContain('3.0');
    expect(el.textContent).toContain('1 offerte(s) · 1 recherchée(s)');
    expect(el.textContent).toContain('1 cercle(s)');
    expect(el.textContent).toContain('Mentor confirmé');
    expect(el.textContent).toContain('4.7');
  });

  it('reste fonctionnel même si certains microservices sont indisponibles et déclenche logout', () => {
    const fixture = TestBed.createComponent(ProfilePage);
    fixture.detectChanges();

    http.expectOne('/api/user-skills/me').flush('down', { status: 503, statusText: 'Unavailable' });
    http.expectOne('/api/user-skills/swap-circles?maxCircles=10').flush('down', { status: 503, statusText: 'Unavailable' });
    http.expectOne('/api/credits/me').flush({ balance: 3.0, totalEarned: 3.0, totalSpent: 0 });
    http.expectOne('/api/exchanges/statistics/my').flush('down', { status: 503, statusText: 'Unavailable' });
    http.expectOne('/api/badges/me').flush('down', { status: 503, statusText: 'Unavailable' });
    http.expectOne('/api/reviews/user/dea2688d-6667-431f-b58e-b470b72b9169/average').flush('down', {
      status: 503,
      statusText: 'Unavailable',
    });

    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Amal Jemli');
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('3.0');

    fixture.componentInstance.logout();
    expect(logoutCalls).toBe(1);
  });
});
