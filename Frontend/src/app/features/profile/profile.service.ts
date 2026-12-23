import { Injectable, computed, effect, inject, signal } from '@angular/core';
import { AuthService } from '../../core/auth/auth.service';
import {
  DEFAULT_PROFILE,
  ProfileData,
  findAvatarColor,
  findAvatarPreset,
} from './profile.models';

const STORAGE_PREFIX = 'skillswap.profile.';
const MAX_AVATAR_BYTES = 2 * 1024 * 1024; // 2 Mo

@Injectable({ providedIn: 'root' })
export class ProfileService {
  private readonly auth = inject(AuthService);

  private readonly state = signal<ProfileData>(DEFAULT_PROFILE);
  readonly profile = this.state.asReadonly();

  readonly avatarColor = computed(() => findAvatarColor(this.state().avatarColor));
  readonly avatarPreset = computed(() => findAvatarPreset(this.state().avatarPreset));
  readonly effectiveDisplayName = computed(() => {
    const custom = this.state().displayName.trim();
    const user = this.auth.user();
    return custom || user?.fullName || user?.username || 'Membre SkillSwap';
  });

  readonly initials = computed(() => {
    const name = this.effectiveDisplayName();
    const words = name.split(/\s+/).filter(Boolean);
    const picked = words.length > 1 ? [words[0], words[words.length - 1]] : words;
    return picked
      .map(w => [...w][0])
      .join('')
      .toLocaleUpperCase('fr') || 'SS';
  });

  constructor() {
    effect(() => {
      const user = this.auth.user();
      if (user?.id) {
        this.state.set(this.load(user.id));
      } else {
        this.state.set(DEFAULT_PROFILE);
      }
    });
  }

  save(patch: Partial<ProfileData>): void {
    const updated: ProfileData = {
      ...this.state(),
      ...patch,
      updatedAt: new Date().toISOString(),
    };
    this.state.set(updated);
    const userId = this.auth.user()?.id;
    if (userId) {
      try {
        localStorage.setItem(STORAGE_PREFIX + userId, JSON.stringify(updated));
      } catch {
        // Quota localStorage dépassé (ex. image trop volumineuse).
      }
    }
  }

  readAvatarFile(file: File): Promise<string> {
    return new Promise((resolve, reject) => {
      if (!file.type.startsWith('image/')) {
        reject(new Error('Le fichier doit être une image (PNG, JPG, WebP ou GIF).'));
        return;
      }
      if (file.size > MAX_AVATAR_BYTES) {
        reject(new Error("L'image ne doit pas dépasser 2 Mo."));
        return;
      }
      const reader = new FileReader();
      reader.onload = () => {
        if (typeof reader.result === 'string') {
          resolve(reader.result);
        } else {
          reject(new Error("Impossible de lire l'image."));
        }
      };
      reader.onerror = () => reject(new Error("Impossible de lire l'image."));
      reader.readAsDataURL(file);
    });
  }

  resetAvatar(): void {
    this.save({
      avatarMode: 'initials',
      avatarColor: 'lavender',
      avatarPreset: 'spark',
      avatarDataUrl: null,
    });
  }

  private load(userId: string): ProfileData {
    try {
      const raw = localStorage.getItem(STORAGE_PREFIX + userId);
      if (!raw) return DEFAULT_PROFILE;
      const parsed = JSON.parse(raw) as Partial<ProfileData>;
      return {
        ...DEFAULT_PROFILE,
        ...parsed,
        languages: Array.isArray(parsed.languages) ? parsed.languages : DEFAULT_PROFILE.languages,
      };
    } catch {
      return DEFAULT_PROFILE;
    }
  }
}
