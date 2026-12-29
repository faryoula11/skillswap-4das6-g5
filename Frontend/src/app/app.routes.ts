import { Type } from '@angular/core';
import { Routes } from '@angular/router';
import { authGuard } from './core/auth/auth.guard';
import { PRIMARY_NAV, SECONDARY_NAV } from './core/navigation/navigation';

/** Pages métier déjà développées ; les autres routes gardent l'écran temporaire. */
const FEATURES: Record<string, () => Promise<Type<unknown>>> = {
  '/decouvrir': () => import('./features/skills/discover-page').then(m => m.DiscoverPage),
  '/mes-competences': () => import('./features/skills/my-skills-page').then(m => m.MySkillsPage),
  '/mes-echanges': () => import('./features/exchange/exchange-page').then(m => m.ExchangePage),
  '/apprentissage': () => import('./features/learning/learning-page').then(m => m.LearningPage),
  '/forum': () => import('./features/forum/forum-page').then(m => m.ForumPage),
  '/recommandations': () => import('./features/recommendations/recommendations-page').then(m => m.RecommendationsPage),
  '/portefeuille': () => import('./features/credit/credit-page').then(m => m.CreditPage),
  '/profil': () => import('./features/profile/profile-page').then(m => m.ProfilePage),
  '/avis': () => import('./features/reviews/reviews-page').then(m => m.ReviewsPage),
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
  // Page d'un sujet du forum (lecture publique ; répondre demande d'être connecté).
  { path: 'forum/:id', title: 'SkillSwap | Forum',
    loadComponent: () => import('./features/forum/forum-topic-page').then(m => m.ForumTopicPage) },
  { path: '**', redirectTo: '' },
];
