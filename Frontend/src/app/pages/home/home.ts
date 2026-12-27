import { Component, computed, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { formatCredits } from '../../features/credit/credit.models';
import { CreditService } from '../../features/credit/credit.service';
import { RatingCard } from '../../features/reviews/rating-card';

/** Raccourci de l'accueil vers une page de l'application. */
interface QuickLink {
  readonly path: string;
  readonly title: string;
  readonly text: string;
  readonly icon: string;
  readonly tone: 'lavender' | 'lime' | 'peach';
}

/** Raccourcis d'un membre connecté : une carte par espace de l'application. */
const MEMBER_LINKS: readonly QuickLink[] = [
  { path: '/mes-competences', title: 'Mes compétences', text: 'Partage ce que tu sais.', icon: '✦', tone: 'lavender' },
  { path: '/apprentissage', title: 'Mon apprentissage', text: 'Suis tes quiz et ta progression.', icon: '↗', tone: 'lime' },
  { path: '/forum', title: 'Forum', text: 'Pose une question à la communauté.', icon: '?', tone: 'peach' },
  { path: '/recommandations', title: 'Pour toi', text: 'Découvre tes recommandations.', icon: '✳', tone: 'peach' },
  { path: '/avis', title: 'Mes avis', text: 'Note tes échanges terminés.', icon: '★', tone: 'lavender' },
  { path: '/profil', title: 'Mon profil', text: 'Ton nom, ton avatar, ton compte.', icon: '◉', tone: 'lime' },
];

/** Raccourcis d'un visiteur : seulement les pages publiques. */
const VISITOR_LINKS: readonly QuickLink[] = [
  { path: '/decouvrir', title: 'Découvrir', text: 'Parcours le catalogue des compétences.', icon: '✦', tone: 'lavender' },
  { path: '/forum', title: 'Forum', text: 'Lis les questions de la communauté.', icon: '?', tone: 'peach' },
];

@Component({
  selector: 'app-home',
  imports: [RouterLink, RatingCard],
  templateUrl: './home.html',
  styleUrl: './home.scss',
})
export class Home {
  readonly auth = inject(AuthService);
  private readonly credits = inject(CreditService);

  /** Solde disponible (chargé par la barre de navigation après la connexion). */
  readonly balance = computed(() => formatCredits(this.credits.summary()?.availableBalance));
  readonly links = computed(() => this.auth.authenticated() ? MEMBER_LINKS : VISITOR_LINKS);

  login(): void {
    void this.auth.login('/');
  }
}
