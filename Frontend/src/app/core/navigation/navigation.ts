export interface NavItem {
  readonly label: string;
  readonly path: string;
  readonly title: string;
  readonly description: string;
  /** Page accessible sans connexion ; toutes les autres sont protégées. */
  readonly isPublic?: boolean;
}

// Navigation métier : pas de liens vers Gateway, Eureka ou Config Server.
export const PRIMARY_NAV: readonly NavItem[] = [
  { label: 'Découvrir', path: '/decouvrir', title: 'Découvrir les compétences', isPublic: true,
    description: 'Explore les compétences proposées par la communauté.' },
  { label: 'Mes compétences', path: '/mes-competences', title: 'Mes compétences',
    description: 'Gère les compétences que tu proposes ou recherches.' },
  { label: 'Mes échanges', path: '/mes-echanges', title: 'Mes échanges',
    description: 'Retrouve tes demandes et tes séances de partage.' },
  { label: 'Apprentissage', path: '/apprentissage', title: 'Mon apprentissage',
    description: 'Retrouve tes quiz, ta progression et tes badges.' },
  { label: 'Forum', path: '/forum', title: 'Forum', isPublic: true,
    description: 'Pose tes questions sur une compétence et aide la communauté.' },
  { label: 'Pour toi', path: '/recommandations', title: 'Recommandations',
    description: 'Découvre des compétences et des membres adaptés à tes intérêts.' },
  { label: 'Avis', path: '/avis', title: 'Mes avis',
    description: 'Retrouve tes futurs avis sur les échanges. Ce service reste à intégrer.' },
];
export const SECONDARY_NAV: readonly NavItem[] = [
  { label: 'Portefeuille', path: '/portefeuille', title: 'Mon portefeuille',
    description: 'Consulte ton solde de crédits-temps et tes transactions.' },
  { label: 'Profil', path: '/profil', title: 'Mon profil',
    description: 'Retrouve les informations de ton compte.' },
];
