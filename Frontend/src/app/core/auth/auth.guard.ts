import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from './auth.service';

/** Laisse passer un utilisateur connecté, sinon ouvre la connexion puis revient sur la page demandée. */
export const authGuard: CanActivateFn = async (_route, state) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  if (auth.authenticated()) return true;

  await auth.login(state.url);
  // Atteint seulement si Keycloak est injoignable : on reste sur la page courante, ou sur l'accueil.
  return router.navigated ? false : router.parseUrl('/');
};
