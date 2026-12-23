import { Injectable, computed, signal } from '@angular/core';
import Keycloak, { KeycloakTokenParsed } from 'keycloak-js';

const KEYCLOAK_CONFIG = {
  url: 'http://localhost:8180',
  realm: 'skillswap',
  clientId: 'skillswap-frontend',
};

/** Secondes avant l'expiration à partir desquelles le token est renouvelé. */
const REFRESH_MARGIN = 30;
const MIN_REFRESH_DELAY = 10;

// sessionStorage ne contient que ces deux repères, jamais de token.
const RETURN_PATH_KEY = 'skillswap.auth.return-path';
const HAD_SESSION_KEY = 'skillswap.auth.had-session';

const ERRORS = {
  unavailable: 'Le service de connexion est indisponible pour le moment. Réessaie dans un instant.',
  cancelled: 'La connexion a été annulée.',
  failed: "La connexion n'a pas abouti. Réessaie.",
  expired: 'Ta session a expiré. Reconnecte-toi pour continuer.',
};

export interface UserProfile {
  readonly id: string;
  readonly username: string;
  readonly fullName: string;
  readonly email: string;
  readonly initials: string;
  readonly roles: readonly string[];
}

/** Construit l'identité à partir du token : rôles du realm et rôles propres au client frontend. */
export function toUserProfile(token: KeycloakTokenParsed): UserProfile {
  const claim = (name: string) => (typeof token[name] === 'string' ? (token[name] as string).trim() : '');
  const username = claim('preferred_username');
  const email = claim('email');
  const fullName =
    [claim('given_name'), claim('family_name')].filter(Boolean).join(' ') || claim('name') || username || email;
  const named = [claim('given_name'), claim('family_name')].filter(Boolean);
  const words = named.length === 2 ? named : fullName.split(/\s+/).filter(Boolean);
  const picked = words.length > 1 ? [words[0], words[words.length - 1]] : words;
  return {
    id: token.sub ?? '',
    username,
    fullName,
    email,
    initials: picked.map(word => [...word][0]).join('').toLocaleUpperCase('fr'),
    roles: [...new Set([
      ...(token.realm_access?.roles ?? []),
      ...(token.resource_access?.[KEYCLOAK_CONFIG.clientId]?.roles ?? []),
    ])],
  };
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly keycloak = new Keycloak(KEYCLOAK_CONFIG);
  private readonly redirectUri = window.location.origin + '/';
  private refreshTimer?: ReturnType<typeof setTimeout>;

  private readonly currentUser = signal<UserProfile | null>(null);
  private readonly currentError = signal<string | null>(null);

  readonly user = this.currentUser.asReadonly();
  readonly error = this.currentError.asReadonly();
  readonly authenticated = computed(() => this.currentUser() !== null);

  /** Appelé avant la première navigation. N'échoue jamais : les pages publiques restent accessibles. */
  async init(): Promise<void> {
    this.keycloak.onAuthSuccess = () => this.syncSession();
    this.keycloak.onAuthRefreshSuccess = () => this.syncSession();
    this.keycloak.onAuthLogout = () => this.syncSession();

    const isLoginReturn = /[#&]state=/.test(window.location.hash);
    const returnPath = sessionStorage.getItem(RETURN_PATH_KEY);
    const hadSession = sessionStorage.getItem(HAD_SESSION_KEY) !== null;
    sessionStorage.removeItem(RETURN_PATH_KEY);

    try {
      await this.keycloak.init({
        flow: 'standard',
        pkceMethod: 'S256',
        checkLoginIframe: false,
        redirectUri: this.redirectUri,
      });
    } catch (error) {
      const code = (error as { error?: string } | undefined)?.error;
      this.currentError.set(code === 'access_denied' ? ERRORS.cancelled : ERRORS.failed);
      return;
    }

    if (isLoginReturn) {
      // Keycloak revient toujours sur l'accueil : on rétablit la page demandée avant que le routeur la lise.
      if (returnPath && /^\/(?!\/)/.test(returnPath)) {
        window.history.replaceState(window.history.state, '', returnPath);
      }
    } else if (hadSession) {
      // Les tokens étant en mémoire, un rechargement les efface : la session Keycloak les redonne sans formulaire.
      // Le repère est retiré d'abord, pour ne jamais tourner en boucle.
      sessionStorage.removeItem(HAD_SESSION_KEY);
      const { pathname, search, hash } = window.location;
      await this.redirectToLogin(pathname + search + hash, 'none');
    }
  }

  /** Redirige vers Keycloak. Ne se termine (avec `error` renseigné) que si la redirection est impossible. */
  login(returnPath = '/'): Promise<void> {
    return this.redirectToLogin(returnPath);
  }

  async logout(): Promise<void> {
    if (await this.isKeycloakReachable()) {
      clearTimeout(this.refreshTimer);
      sessionStorage.removeItem(HAD_SESSION_KEY);
      await this.keycloak.logout({ redirectUri: this.redirectUri });
    } else {
      // La session Keycloak reste ouverte : mieux vaut le dire que simuler une déconnexion.
      this.currentError.set(ERRORS.unavailable);
    }
  }

  hasRole(role: string): boolean {
    return this.currentUser()?.roles.includes(role) ?? false;
  }

  clearError(): void {
    this.currentError.set(null);
  }

  /** Token valide pour un appel API, renouvelé si besoin ; `null` si l'utilisateur n'est pas connecté. */
  async getToken(): Promise<string | null> {
    if (!this.keycloak.authenticated) return null;
    await this.refresh(REFRESH_MARGIN);
    return this.keycloak.authenticated && !this.keycloak.isTokenExpired() ? (this.keycloak.token ?? null) : null;
  }

  private async redirectToLogin(returnPath: string, prompt?: 'none'): Promise<void> {
    this.clearError();
    if (!(await this.isKeycloakReachable())) {
      this.currentError.set(ERRORS.unavailable);
      return;
    }
    sessionStorage.setItem(RETURN_PATH_KEY, returnPath);
    try {
      await this.keycloak.login({ redirectUri: this.redirectUri, prompt });
    } catch {
      this.currentError.set(ERRORS.failed);
    }
  }

  private async refresh(minValidity: number): Promise<void> {
    try {
      await this.keycloak.updateToken(minValidity);
    } catch {
      // Session refusée par Keycloak : keycloak-js a déjà effacé les tokens. Sinon, panne réseau : on réessaiera.
      if (this.keycloak.authenticated) this.scheduleRefresh();
      else this.currentError.set(ERRORS.expired);
    }
  }

  private scheduleRefresh(): void {
    clearTimeout(this.refreshTimer);
    const expiresAt = this.keycloak.tokenParsed?.exp;
    if (!expiresAt) return;
    const remaining = expiresAt + (this.keycloak.timeSkew ?? 0) - Date.now() / 1000;
    const delay = Math.max(remaining - REFRESH_MARGIN, MIN_REFRESH_DELAY);
    this.refreshTimer = setTimeout(() => void this.refresh(-1), delay * 1000);
  }

  private syncSession(): void {
    clearTimeout(this.refreshTimer);
    const token = this.keycloak.authenticated ? this.keycloak.tokenParsed : undefined;
    this.currentUser.set(token ? toUserProfile(token) : null);
    if (token) {
      sessionStorage.setItem(HAD_SESSION_KEY, '1');
      this.scheduleRefresh();
    } else {
      sessionStorage.removeItem(HAD_SESSION_KEY);
    }
  }

  /** Évite d'envoyer l'utilisateur sur une page d'erreur du navigateur si Keycloak est arrêté. */
  private async isKeycloakReachable(): Promise<boolean> {
    try {
      await fetch(`${KEYCLOAK_CONFIG.url}/realms/${KEYCLOAK_CONFIG.realm}`, {
        mode: 'no-cors',
        cache: 'no-store',
        signal: AbortSignal.timeout(5000),
      });
      return true;
    } catch {
      return false;
    }
  }
}
