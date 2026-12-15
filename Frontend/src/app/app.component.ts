import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from './services/auth.service';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    <div class="app-shell">
      <header class="topbar">
        <div class="brand">
          <span class="brand-logo">SS</span>
          <div>
            <strong>SkillSwap</strong>
            <span class="brand-tag">Crédits-Temps &middot; MS4</span>
          </div>
        </div>

        @if (auth.isAuthenticated()) {
          <nav class="nav">
            <a routerLink="/dashboard" routerLinkActive="active">Portefeuille</a>
            <a routerLink="/transactions" routerLinkActive="active">Transactions</a>
            <a routerLink="/holds" routerLinkActive="active">Blocages (Escrow)</a>
            @if (auth.isAdmin()) {
              <a routerLink="/admin" routerLinkActive="active">Administration</a>
            }
          </nav>

          <div class="user-box">
            <div class="user-info">
              <strong>{{ auth.currentUser()?.username }}</strong>
              <span class="muted">{{ auth.isAdmin() ? 'ADMIN' : 'MEMBRE' }}</span>
            </div>
            <button class="btn btn-sm btn-secondary" (click)="auth.logout(false)">Déconnexion</button>
          </div>
        }
      </header>

      <main class="main-content">
        @if (auth.authError()) {
          <div class="alert alert-error">{{ auth.authError() }}</div>
        }

        @if (auth.isAuthenticated()) {
          <router-outlet />
        } @else {
          <section class="login-wrapper">
            <div class="card login-card">
              <h1>Connexion à SkillSwap Crédits</h1>
              <p class="subtitle">
                Authentification centralisée via <strong>Keycloak</strong> (realm <code>skillswap</code>)
                et appels routés vers l'<strong>API Gateway (:8090)</strong>.
              </p>

              <button class="btn btn-primary btn-lg" (click)="auth.loginWithKeycloak()">
                Se connecter avec Keycloak (OIDC PKCE)
              </button>

              <div class="divider"><span>ou connexion rapide avec jeton JWT</span></div>

              <div class="token-box">
                <textarea
                  rows="3"
                  [(ngModel)]="manualJwt"
                  placeholder="Collez un access_token Keycloak (Bearer ...) si http://localhost:4200/* n'est pas encore dans les Redirect URIs du client Keycloak"
                ></textarea>
                <button class="btn btn-secondary" (click)="useManualToken()">Utiliser ce jeton JWT</button>
              </div>
            </div>
          </section>
        }
      </main>
    </div>
  `
})
export class AppComponent {
  readonly auth = inject(AuthService);
  manualJwt = '';

  useManualToken(): void {
    if (this.auth.setToken(this.manualJwt)) {
      this.manualJwt = '';
    }
  }
}
