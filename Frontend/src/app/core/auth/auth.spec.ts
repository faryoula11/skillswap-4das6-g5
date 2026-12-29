import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { routes } from '../../app.routes';
import { authGuard } from './auth.guard';
import { authInterceptor } from './auth.interceptor';
import { AuthService, toUserProfile } from './auth.service';

describe('Identité Keycloak', () => {
  it('calcule les initiales, avec repli sur le nom puis l’identifiant', () => {
    expect(toUserProfile({ given_name: 'élodie marie', family_name: 'Ben Ali' }).initials).toBe('ÉB');
    expect(toUserProfile({ name: 'Nour El Amri' }).initials).toBe('NA');
    expect(toUserProfile({ preferred_username: 'learner' }).initials).toBe('L');
  });
  it('réunit les rôles du realm et du client, sans ceux des autres clients', () => {
    const { roles } = toUserProfile({
      realm_access: { roles: ['USER'] },
      resource_access: { 'skillswap-frontend': { roles: ['USER', 'ADMIN'] }, account: { roles: ['manage-account'] } },
    });
    expect(roles).toEqual(['USER', 'ADMIN']);
  });
});

describe('Routes', () => {
  it('ne laisse publics que l’accueil, Découvrir, le Forum (lecture) et la vérification d’un certificat', () => {
    const open = routes.filter(r => r.loadComponent && !r.canActivate?.includes(authGuard)).map(r => r.path);
    expect(open).toEqual(['', 'decouvrir', 'forum', 'certificat', 'certificat/:code', 'forum/:id']);
  });
});

describe('authInterceptor', () => {
  const send = async (url: string, token: string | null) => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: { getToken: async () => token } },
      ],
    });
    TestBed.inject(HttpClient).get(url).subscribe();
    await new Promise(resolve => setTimeout(resolve));
    return TestBed.inject(HttpTestingController).expectOne(url).request.headers.get('Authorization');
  };

  it('ajoute le JWT à notre API', async () => expect(await send('/api/exchanges', 'jwt')).toBe('Bearer jwt'));
  it('n’ajoute rien si l’utilisateur est déconnecté', async () => expect(await send('/api/skills', null)).toBeNull());
  for (const url of ['https://exemple.com/api/skills', '//exemple.com/api/skills', '/apixyz', '/api/../autre']) {
    it(`n’envoie pas le JWT à ${url}`, async () => expect(await send(url, 'jwt')).toBeNull());
  }
});
