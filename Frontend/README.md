# SkillSwap — socle commun Angular

Première version du frontend commun, dans le style Creative Studio validé :
navbar flottante, couleurs violet électrique et vert citron, bento grid, illustration originale.

## Démarrage

Le projet a été généré avec Angular CLI 21.2.29, Node.js 24.22.2 et npm 11.19.1.
Copier les fichiers de ce dossier à la racine de `Frontend/` du dépôt SkillSwap (ne pas écraser un frontend existant sans vérification).

```powershell
cd Frontend
npm install
npm start
```

Ouvrir http://localhost:4200. Pour le build : `npm run build`.
Pour les tests : `npm test -- --watch=false`.
Le téléchargement des dépendances était indisponible dans l'environnement de préparation ;
la compilation et le test du rendu sont donc à effectuer sur la machine de l'équipe.

## Structure

```
src/app/
  core/auth/                   # connexion Keycloak, protection des pages, JWT
  core/navigation/             # configuration commune des liens
  layout/navbar/               # navbar réutilisable, desktop et mobile
  pages/home/                  # accueil commun (sans données fictives métier)
  pages/feature-placeholder/   # écran temporaire des routes métier
  app.routes.ts                # routes chargées à la demande
  app.config.ts                # Router et HttpClient
src/styles.scss                # couleurs et composants de base
public/exchange-hero.png       # illustration originale
proxy.conf.json                # /api/** → Gateway :8090 en développement
```

## Correspondance menu / services

| Lien de navigation | Route Angular | Service |
| --- | --- | --- |
| Découvrir | /decouvrir | skill-service |
| Mes compétences | /mes-competences | skill-service |
| Mes échanges | /mes-echanges | exchange-service |
| Apprentissage | /apprentissage | learning-service |
| Pour toi | /recommandations | recommendation-service |
| Crédits | /portefeuille | credit-service |
| Profil | /profil | Keycloak |
| Avis | /avis | review-service (à intégrer) |

Gateway, Eureka et Config Server ne sont pas des fonctions utilisateur. Les dossiers user-service
et notification-service ne contenaient qu'un .gitkeep lors de la préparation et le README backend
les indique hors périmètre. Aucune API n'est appelée dans cette version.

## Design system

`src/styles.scss` contient les variables (couleurs, typographies, espacements `--space-1` à `--space-7`,
angles `--radius-*`) et les classes partagées. Les réutiliser avant d'écrire du SCSS dans un composant.

| Élément | Classes |
| --- | --- |
| Titres | `page-title`, `section-title` |
| Boutons | `button` + `button-primary`, `button-secondary` ou `button-dark` |
| Cartes | `card`, + `card-lime` ou `card-lavender`, + `card-interactive` si cliquable |
| Formulaires | `field` > `field-label`, `input`, `field-hint` ou `field-error` |
| Badges | `badge`, + `badge-info`, `badge-success`, `badge-warning` ou `badge-danger` |

```html
<div class="field">
  <label class="field-label" for="titre">Titre</label>
  <input class="input" id="titre" aria-describedby="titre-erreur" aria-invalid="true">
  <p class="field-error" id="titre-erreur">Le titre est obligatoire.</p>
</div>
```

## Travail en équipe

Chaque membre peut créer son propre dossier feature, par exemple
`src/app/features/exchange/`, puis remplacer le chargement de son écran temporaire par
le composant de son service dans `app.routes.ts`. Ne pas dupliquer la navbar.
Tous les styles doivent réutiliser les variables de `src/styles.scss`.

Les compteurs et le solde restent non renseignés tant que Keycloak et les API
ne sont pas connectés. Les familles Space Grotesk et Plus Jakarta Sans sont prévues
dans les styles ; elles utilisent une police système de secours si non installées.

## Authentification

Keycloak (http://localhost:8180, realm `skillswap`) doit contenir un client `skillswap-frontend` :

| Réglage | Valeur |
| --- | --- |
| Client authentication | Off (client public) |
| Authentication flow | Standard flow uniquement |
| Valid redirect URIs | `http://localhost:4200/` |
| Valid post logout redirect URIs | `http://localhost:4200/` |
| Web origins | `http://localhost:4200` |
| PKCE Method (onglet Advanced) | S256 |

- Une page est privée par défaut. Pour la rendre publique : `isPublic: true` dans `navigation.ts`.
- Appeler l'API avec une URL relative (`/api/...`) : le JWT est ajouté automatiquement.
- Identité et rôles : `inject(AuthService).user()` et `hasRole('ADMIN')`. Ces contrôles servent à l'affichage ;
  la vraie vérification des droits reste côté backend.
- Les tokens restent en mémoire. Après un rechargement, la session Keycloak est reprise sans formulaire.
