import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService, UserProfile } from '../../core/auth/auth.service';
import { RecommendationsPage } from './recommendations-page';

describe('RecommendationsPage (/recommandations)', () => {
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
      imports: [RecommendationsPage],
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

  afterEach(() => http.verify());

  it('affiche les compétences recommandées et les meilleurs enseignants depuis Neo4j', () => {
    const fixture = TestBed.createComponent(RecommendationsPage);
    fixture.detectChanges();

    http.expectOne('/api/recommendations/skills?limit=6').flush([
      {
        skillId: 4,
        skillName: 'Docker',
        similarPeersCount: 3,
        availableMentorsCount: 2,
        reason: 'Filtrage collaboratif : 3 membres similaires.',
      },
    ]);
    http.expectOne('/api/skills?page=0&size=100').flush({
      content: [{ id: 4, name: 'Docker', description: 'Containers', categoryId: 1, categoryName: 'Web' }],
      page: 0,
      size: 100,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    });
    http.expectOne('/api/recommendations/teachers?skillId=4&limit=6').flush([
      {
        userId: 'feryel-uuid',
        skillId: 4,
        skillName: 'Docker',
        level: 'EXPERT',
        averageRating: 4.9,
        completedExchanges: 5,
      },
    ]);

    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Docker');
    expect(el.textContent).toContain('4.9');
    expect(el.textContent).toContain('feryel-uuid');
  });
});
