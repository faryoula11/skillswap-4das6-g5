import { Injectable, signal, computed } from '@angular/core';
import { environment } from '../../environments/environment';

export interface AuthUser {
  sub: string;
  username: string;
  email: string;
  roles: string[];
  exp: number;
}

const TOKEN_STORAGE_KEY = 'skillswap_access_token';
const VERIFIER_STORAGE_KEY = 'skillswap_pkce_verifier';
const STATE_STORAGE_KEY = 'skillswap_oauth_state';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly tokenSignal = signal<string | null>(this.loadValidToken());
  readonly authError = signal<string | null>(null);

  readonly token = this.tokenSignal.asReadonly();
  readonly isAuthenticated = computed(() => this.tokenSignal() !== null);
  readonly currentUser = computed<AuthUser | null>(() => {
    const raw = this.tokenSignal();
    return raw ? this.decodeJwt(raw) : null;
  });
  readonly isAdmin = computed(() => {
    const roles = this.currentUser()?.roles ?? [];
    return roles.includes('ADMIN') || roles.includes('credit_admin');
  });

  async handleCallbackIfPresent(): Promise<void> {
    const params = new URLSearchParams(window.location.search);
    const code = params.get('code');
    const state = params.get('state');
    const error = params.get('error');

    if (error) {
      this.authError.set(`Erreur Keycloak : ${params.get('error_description') || error}`);
      window.history.replaceState({}, document.title, window.location.pathname);
      return;
    }

    if (!code) {
      return;
    }

    const expectedState = sessionStorage.getItem(STATE_STORAGE_KEY);
    const verifier = sessionStorage.getItem(VERIFIER_STORAGE_KEY);
    sessionStorage.removeItem(STATE_STORAGE_KEY);
    sessionStorage.removeItem(VERIFIER_STORAGE_KEY);

    if (!verifier || (expectedState && state !== expectedState)) {
      this.authError.set('État OAuth2 PKCE invalide ou expiré. Veuillez réessayer.');
      window.history.replaceState({}, document.title, window.location.pathname);
      return;
    }

    try {
      const body = new URLSearchParams({
        grant_type: 'authorization_code',
        client_id: environment.keycloak.clientId,
        code,
        redirect_uri: window.location.origin + '/',
        code_verifier: verifier
      });

      const response = await fetch(`${environment.keycloak.issuerUrl}/protocol/openid-connect/token`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
        body: body.toString()
      });

      if (!response.ok) {
        const text = await response.text();
        throw new Error(`Échec d'échange du code Keycloak (${response.status}) : ${text}`);
      }

      const data = (await response.json()) as { access_token?: string };
      if (!data.access_token) {
        throw new Error('Jeton access_token absent de la réponse Keycloak');
      }
      this.setToken(data.access_token);
      this.authError.set(null);
    } catch (err) {
      this.authError.set(err instanceof Error ? err.message : 'Erreur lors de la connexion Keycloak');
    } finally {
      window.history.replaceState({}, document.title, window.location.pathname);
    }
  }

  async loginWithKeycloak(): Promise<void> {
    this.authError.set(null);
    const verifier = this.randomString(64);
    const state = this.randomString(24);
    const challenge = await this.pkceChallenge(verifier);

    sessionStorage.setItem(VERIFIER_STORAGE_KEY, verifier);
    sessionStorage.setItem(STATE_STORAGE_KEY, state);

    const authUrl = new URL(`${environment.keycloak.issuerUrl}/protocol/openid-connect/auth`);
    authUrl.searchParams.set('client_id', environment.keycloak.clientId);
    authUrl.searchParams.set('response_type', 'code');
    authUrl.searchParams.set('scope', 'openid profile email');
    authUrl.searchParams.set('redirect_uri', window.location.origin + '/');
    authUrl.searchParams.set('state', state);
    authUrl.searchParams.set('code_challenge', challenge);
    authUrl.searchParams.set('code_challenge_method', 'S256');

    window.location.href = authUrl.toString();
  }

  setToken(rawToken: string): boolean {
    const cleaned = rawToken.replace(/^Bearer\s+/i, '').trim();
    const decoded = this.decodeJwt(cleaned);
    if (!decoded) {
      this.authError.set('Le jeton JWT fourni est invalide ou mal formé.');
      return false;
    }
    if (decoded.exp && decoded.exp * 1000 < Date.now()) {
      this.authError.set('Le jeton JWT est déjà expiré.');
      return false;
    }
    localStorage.setItem(TOKEN_STORAGE_KEY, cleaned);
    this.tokenSignal.set(cleaned);
    this.authError.set(null);
    return true;
  }

  logout(redirectToKeycloak = false): void {
    localStorage.removeItem(TOKEN_STORAGE_KEY);
    this.tokenSignal.set(null);
    if (redirectToKeycloak) {
      const logoutUrl = new URL(`${environment.keycloak.issuerUrl}/protocol/openid-connect/logout`);
      logoutUrl.searchParams.set('client_id', environment.keycloak.clientId);
      logoutUrl.searchParams.set('post_logout_redirect_uri', window.location.origin + '/');
      window.location.href = logoutUrl.toString();
    }
  }

  private loadValidToken(): string | null {
    const stored = localStorage.getItem(TOKEN_STORAGE_KEY);
    if (!stored) return null;
    const decoded = this.decodeJwt(stored);
    if (!decoded || (decoded.exp && decoded.exp * 1000 < Date.now())) {
      localStorage.removeItem(TOKEN_STORAGE_KEY);
      return null;
    }
    return stored;
  }

  private decodeJwt(token: string): AuthUser | null {
    try {
      const parts = token.split('.');
      if (parts.length !== 3) return null;
      const base64 = parts[1].replace(/-/g, '+').replace(/_/g, '/');
      const padded = base64.padEnd(base64.length + ((4 - (base64.length % 4)) % 4), '=');
      const payload = JSON.parse(atob(padded)) as {
        sub?: string;
        preferred_username?: string;
        email?: string;
        exp?: number;
        realm_access?: { roles?: string[] };
      };
      if (!payload.sub) return null;
      return {
        sub: payload.sub,
        username: payload.preferred_username || payload.sub,
        email: payload.email || '',
        roles: payload.realm_access?.roles ?? [],
        exp: payload.exp ?? 0
      };
    } catch {
      return null;
    }
  }

  private randomString(length: number): string {
    const chars = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~';
    const bytes = new Uint8Array(length);
    crypto.getRandomValues(bytes);
    return Array.from(bytes, (b) => chars[b % chars.length]).join('');
  }

  private async pkceChallenge(verifier: string): Promise<string> {
    const data = new TextEncoder().encode(verifier);
    const digest = await crypto.subtle.digest('SHA-256', data);
    const bytes = new Uint8Array(digest);
    let binary = '';
    bytes.forEach((b) => (binary += String.fromCharCode(b)));
    return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  }
}
