import { Injectable, inject } from '@angular/core';
import { AuthService } from '../../core/auth/auth.service';
import { ProfileService } from '../profile/profile.service';
import { displayName } from './forum.models';

/**
 * Nom affiché pour un auteur du forum.
 * - Pour le membre connecté : toujours le nom choisi dans sa page Profil
 *   (ainsi tous ses sujets et réponses portent le même nom).
 * - Pour les autres : le nom enregistré par le forum (synchronisé côté backend avec Keycloak).
 */
@Injectable({ providedIn: 'root' })
export class ForumNames {
  private readonly auth = inject(AuthService);
  private readonly profile = inject(ProfileService);

  of(name: string | null | undefined, id: string): string {
    const me = this.auth.user()?.id;
    return me && id === me ? this.profile.effectiveDisplayName() : displayName(name, id);
  }
}
