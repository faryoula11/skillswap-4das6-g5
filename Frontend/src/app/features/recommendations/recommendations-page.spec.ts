import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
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

  afterEach(() => {
    // Les noms des formateurs sont demandés à l'annuaire de skill-service.
    http.match(r => r.url === '/api/user-skills/members').forEach(r => r.flush([]));
    http.verify();
  });

  it('affiche les compétences recommandées et les meilleurs enseignants depuis Neo4j', async () => {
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
    // Le formateur est affiché par son nom, demandé à l'annuaire de skill-service, jamais par son identifiant.
    await Promise.resolve();
    http.expectOne(r => r.url === '/api/user-skills/members' && r.params.get('ids') === 'feryel-uuid')
      .flush([{ userId: 'feryel-uuid', name: 'Feryel Ben Salah' }]);
    fixture.detectChanges();
    expect(el.textContent).toContain('Feryel Ben Salah');
    expect(el.textContent).not.toContain('feryel-uuid');
  });

  describe('vers une demande d’échange', () => {
    const skill = (skillId: number, skillName: string) =>
      ({ skillId, skillName, similarPeersCount: 1, availableMentorsCount: 1, reason: 'Membres similaires.' });
    const teacher = (userId: string, skillId = 4) =>
      ({ userId, skillId, skillName: 'Docker', level: 'EXPERT', averageRating: 4.5, completedExchanges: 2 });

    const load = () => {
      const fixture = TestBed.createComponent(RecommendationsPage);
      fixture.detectChanges();
      http.expectOne('/api/recommendations/skills?limit=6').flush([skill(4, 'Docker'), skill(5, 'Kubernetes')]);
      http.expectOne('/api/skills?page=0&size=100').flush({ content: [], page: 0, size: 100, totalElements: 0, totalPages: 0, first: true, last: true });
      http.expectOne('/api/recommendations/teachers?skillId=4&limit=6').flush([teacher('feryel-uuid'), teacher('amal-uuid')]);
      fixture.detectChanges();
      return fixture.nativeElement as HTMLElement;
    };

    afterEach(() => vi.restoreAllMocks());

    it('« Trouver un formateur » charge les formateurs de la compétence et amène à leur liste', () => {
      const scroll = vi.fn();
      Object.defineProperty(HTMLElement.prototype, 'scrollIntoView', { value: scroll, configurable: true });
      try {
        const el = load();
        const buttons = [...el.querySelectorAll('button')].filter(b => b.textContent?.trim() === 'Trouver un formateur');
        expect(buttons.length).toBe(2);
        expect(el.textContent).not.toContain('Meilleurs mentors');

        buttons[1].click();
        http.expectOne('/api/recommendations/teachers?skillId=5&limit=6').flush([]);
        expect(document.activeElement?.id).toBe('rec-teachers-title');
        expect(scroll).toHaveBeenCalledWith(expect.objectContaining({ block: 'start' }));
      } finally {
        delete (HTMLElement.prototype as Partial<HTMLElement>).scrollIntoView;
      }
    });

    it('« Demander un échange » ouvre Mes échanges avec le formateur et la compétence, hors de l’URL', () => {
      const el = load();
      const router = TestBed.inject(Router);
      const navigate = vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);
      const links = [...el.querySelectorAll<HTMLAnchorElement>('a')].filter(a => a.textContent?.includes('Demander un échange'));

      // Le formateur qui est l'utilisateur connecté n'a pas de bouton
      expect(links.length).toBe(1);
      expect(links[0].getAttribute('href')).toBe('/mes-echanges');

      links[0].click();
      const [url, extras] = navigate.mock.calls[0];
      expect(router.serializeUrl(url as never)).toBe('/mes-echanges');
      expect(extras?.state).toEqual({ skillswapPreparedRequest: { teacherId: 'feryel-uuid', skillId: 4 } });
    });
  });
});
