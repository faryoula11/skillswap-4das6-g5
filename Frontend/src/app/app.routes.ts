import { Type } from '@angular/core';
import { Routes } from '@angular/router';
import { authGuard } from './core/auth/auth.guard';
import { PRIMARY_NAV, SECONDARY_NAV } from './core/navigation/navigation';

/** Pages métier déjà développées ; les autres routes gardent l'écran temporaire. */
const FEATURES: Record<string, () => Promise<Type<unknown>>> = {
  '/mes-echanges': () => import('./features/exchange/exchange-page').then(m => m.ExchangePage),
  '/apprentissage': () => import('./features/learning/learning-page').then(m => m.LearningPage),
};
const placeholder = () => import('./pages/feature-placeholder/feature-placeholder').then(m => m.FeaturePlaceholder);

export const routes: Routes = [
  { path: '', title: 'SkillSwap | Accueil', pathMatch: 'full',
    loadComponent: () => import('./pages/home/home').then(m => m.Home) },
  ...[...PRIMARY_NAV, ...SECONDARY_NAV].map(item => ({
    path: item.path.slice(1),
    title: 'SkillSwap | ' + item.title,
    canActivate: item.isPublic ? [] : [authGuard],
    data: { title: item.title, description: item.description },
    loadComponent: FEATURES[item.path] ?? placeholder,
  })),
  // Vérification publique d'un certificat : lien partageable, hors du menu.
  ...['certificat', 'certificat/:code'].map(path => ({
    path, title: 'SkillSwap | Vérifier un certificat',
    loadComponent: () => import('./features/learning/certificate-verify').then(m => m.CertificateVerify),
  })),
  { path: '**', redirectTo: '' },
];
