import { Type } from '@angular/core';
import { Routes } from '@angular/router';
import { authGuard } from './core/auth/auth.guard';
import { PRIMARY_NAV, SECONDARY_NAV } from './core/navigation/navigation';

/** Pages métier déjà développées ; les autres routes gardent l'écran temporaire. */
const FEATURES: Record<string, () => Promise<Type<unknown>>> = {
  '/decouvrir': () => import('./features/skills/discover-page').then(m => m.DiscoverPage),
  '/mes-competences': () => import('./features/skills/my-skills-page').then(m => m.MySkillsPage),
  '/mes-echanges': () => import('./features/exchange/exchange-page').then(m => m.ExchangePage),
  '/recommandations': () => import('./features/recommendations/recommendations-page').then(m => m.RecommendationsPage),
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
  { path: '**', redirectTo: '' },
];
