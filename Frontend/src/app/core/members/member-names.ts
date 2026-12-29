import { HttpClient } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { AuthService } from '../auth/auth.service';

interface MemberName {
  readonly userId: string;
  readonly name: string;
}

/** Au plus 100 identifiants par appel (limite de skill-service). */
const CHUNK = 100;

/**
 * Noms affichés des membres, pour ne jamais montrer un identifiant Keycloak.
 * Les noms viennent de l'annuaire de skill-service (GET /api/user-skills/members) ;
 * les pages peuvent aussi en ajouter (ex. les partenaires connus d'exchange-service).
 * Les identifiants inconnus sont demandés automatiquement, par lots, la première fois qu'on les affiche.
 */
@Injectable({ providedIn: 'root' })
export class MemberNames {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthService);

  private readonly names = signal<ReadonlyMap<string, string>>(new Map());
  private readonly requested = new Set<string>();
  private queue: string[] = [];

  /** « Toi » pour le membre connecté, son nom s'il est connu, sinon « Membre a1b2c3 ». */
  label(userId: string, currentUserId?: string): string {
    if (!userId) return 'Membre';
    if (currentUserId && userId === currentUserId) return 'Toi';
    const known = this.names().get(userId);
    if (known) return known;
    this.request(userId);
    return userId === 'deleted-user' ? 'Membre supprimé' : 'Membre ' + userId.slice(0, 6);
  }

  /** Ajoute des noms déjà connus par une autre source. */
  add(entries: readonly MemberName[]): void {
    const valid = entries.filter(e => e.userId && e.name?.trim());
    if (valid.length === 0) return;
    this.names.update(current => {
      const next = new Map(current);
      for (const e of valid) next.set(e.userId, e.name.trim());
      return next;
    });
  }

  private request(userId: string): void {
    if (this.requested.has(userId) || userId === 'deleted-user' || !this.auth.authenticated()) return;
    this.requested.add(userId);
    this.queue.push(userId);
    if (this.queue.length === 1) queueMicrotask(() => this.flush());
  }

  private flush(): void {
    const ids = this.queue;
    this.queue = [];
    for (let i = 0; i < ids.length; i += CHUNK) {
      const chunk = ids.slice(i, i + CHUNK);
      this.http.get<MemberName[]>('/api/user-skills/members', { params: { ids: chunk.join(',') } })
        .subscribe({ next: list => this.add(list), error: () => undefined });
    }
  }
}
