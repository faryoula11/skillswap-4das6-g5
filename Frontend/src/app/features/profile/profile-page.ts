import { Component, DestroyRef, computed, effect, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { WALLET_STATUS, formatCredits } from '../credit/credit.models';
import { CreditService } from '../credit/credit.service';
import {
  AVATAR_COLORS,
  AVATAR_PRESETS,
  AVAILABILITY_OPTIONS,
  AvatarColorId,
  AvatarMode,
  AvailabilityOption,
  SUGGESTED_LANGUAGES,
  findAvatarColor,
  findAvatarPreset,
} from './profile.models';
import { ProfileService } from './profile.service';

const BIO_MAX_LENGTH = 500;

@Component({
  selector: 'app-profile-page',
  imports: [RouterLink],
  templateUrl: './profile-page.html',
  styleUrl: './profile-page.scss',
})
export class ProfilePage {
  readonly auth = inject(AuthService);
  private readonly profileService = inject(ProfileService);
  private readonly creditService = inject(CreditService);
  private readonly destroyRef = inject(DestroyRef);

  readonly bioMaxLength = BIO_MAX_LENGTH;
  readonly avatarColors = AVATAR_COLORS;
  readonly avatarPresets = AVATAR_PRESETS;
  readonly availabilityOptions = AVAILABILITY_OPTIONS;
  readonly suggestedLanguages = SUGGESTED_LANGUAGES;
  readonly walletStatuses = WALLET_STATUS;
  readonly formatCredits = formatCredits;

  readonly walletSummary = this.creditService.summary;

  // Édition de l'avatar
  readonly customizerOpen = signal(false);
  readonly avatarMode = signal<AvatarMode>('initials');
  readonly avatarColorId = signal<AvatarColorId>('lavender');
  readonly avatarPresetId = signal('spark');
  readonly avatarDataUrl = signal<string | null>(null);
  readonly uploadError = signal<string | null>(null);

  // Formulaire de profil & bio
  readonly displayName = signal('');
  readonly headline = signal('');
  readonly bio = signal('');
  readonly city = signal('');
  readonly languages = signal<string[]>([]);
  readonly newLanguage = signal('');
  readonly availability = signal<AvailabilityOption>('Flexible');
  readonly linkedinUrl = signal('');
  readonly portfolioUrl = signal('');

  // Options & préférences
  readonly lowBalanceAlert = signal(true);
  readonly emailNotifications = signal(true);
  readonly publicProfile = signal(true);

  readonly notice = signal<{ readonly success: boolean; readonly message: string } | null>(null);
  readonly copiedId = signal(false);

  readonly selectedColor = computed(() => findAvatarColor(this.avatarColorId()));
  readonly selectedPreset = computed(() => findAvatarPreset(this.avatarPresetId()));
  readonly bioCount = computed(() => this.bio().length);

  readonly previewDisplayName = computed(() => {
    const custom = this.displayName().trim();
    const user = this.auth.user();
    return custom || user?.fullName || user?.username || 'Membre SkillSwap';
  });

  readonly previewInitials = computed(() => {
    const name = this.previewDisplayName();
    const words = name.split(/\s+/).filter(Boolean);
    const picked = words.length > 1 ? [words[0], words[words.length - 1]] : words;
    return picked.map(w => [...w][0]).join('').toLocaleUpperCase('fr') || 'SS';
  });

  readonly roles = computed(() => {
    const all = this.auth.user()?.roles ?? [];
    return all.filter(r => !r.startsWith('default-roles-') && r !== 'offline_access' && r !== 'uma_authorization');
  });

  readonly availableSuggestedLanguages = computed(() => {
    const current = new Set(this.languages().map(l => l.toLocaleLowerCase('fr')));
    return SUGGESTED_LANGUAGES.filter(lang => !current.has(lang.toLocaleLowerCase('fr')));
  });

  readonly updatedAtLabel = computed(() => {
    const iso = this.profileService.profile().updatedAt;
    if (!iso) return null;
    return new Intl.DateTimeFormat('fr-FR', { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(iso));
  });

  constructor() {
    effect(() => {
      const p = this.profileService.profile();
      this.avatarMode.set(p.avatarMode);
      this.avatarColorId.set(p.avatarColor);
      this.avatarPresetId.set(p.avatarPreset);
      this.avatarDataUrl.set(p.avatarDataUrl);
      this.displayName.set(p.displayName);
      this.headline.set(p.headline);
      this.bio.set(p.bio);
      this.city.set(p.city);
      this.languages.set([...p.languages]);
      this.availability.set(p.availability);
      this.linkedinUrl.set(p.linkedinUrl);
      this.portfolioUrl.set(p.portfolioUrl);
      this.lowBalanceAlert.set(p.lowBalanceAlert);
      this.emailNotifications.set(p.emailNotifications);
      this.publicProfile.set(p.publicProfile);
    });

    if (this.auth.authenticated() && !this.creditService.summary()) {
      try {
        this.creditService.getMySummary().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({ error: () => undefined });
      } catch {
        // HttpClient absent dans certains tests isolés.
      }
    }
  }

  toggleCustomizer(): void {
    this.customizerOpen.update(open => !open);
    this.uploadError.set(null);
  }

  setAvatarMode(mode: AvatarMode): void {
    this.avatarMode.set(mode);
    this.uploadError.set(null);
  }

  async onFileSelected(event: Event): Promise<void> {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (!file) return;
    this.uploadError.set(null);
    try {
      const dataUrl = await this.profileService.readAvatarFile(file);
      this.avatarDataUrl.set(dataUrl);
      this.avatarMode.set('upload');
      this.profileService.save({ avatarDataUrl: dataUrl, avatarMode: 'upload' });
      this.notice.set({ success: true, message: 'Avatar mis à jour.' });
    } catch (err) {
      this.uploadError.set(err instanceof Error ? err.message : "Impossible d'importer cette image.");
    } finally {
      input.value = '';
    }
  }

  applyAvatarImmediately(): void {
    this.profileService.save({
      avatarMode: this.avatarMode(),
      avatarColor: this.avatarColorId(),
      avatarPreset: this.avatarPresetId(),
      avatarDataUrl: this.avatarDataUrl(),
    });
    this.notice.set({ success: true, message: 'Ton avatar a été enregistré.' });
  }

  resetAvatar(): void {
    this.profileService.resetAvatar();
    this.uploadError.set(null);
    this.notice.set({ success: true, message: 'Avatar réinitialisé aux initiales.' });
  }

  updateBio(value: string): void {
    this.bio.set(value.slice(0, BIO_MAX_LENGTH));
  }

  addLanguage(raw?: string): void {
    const lang = (raw ?? this.newLanguage()).trim();
    if (!lang) return;
    const exists = this.languages().some(l => l.toLocaleLowerCase('fr') === lang.toLocaleLowerCase('fr'));
    if (!exists && this.languages().length < 8) {
      this.languages.update(list => [...list, lang]);
    }
    if (!raw) this.newLanguage.set('');
  }

  removeLanguage(lang: string): void {
    this.languages.update(list => list.filter(item => item !== lang));
  }

  saveProfile(): void {
    this.profileService.save({
      displayName: this.displayName().trim(),
      headline: this.headline().trim(),
      bio: this.bio().trim(),
      city: this.city().trim(),
      languages: this.languages(),
      availability: this.availability(),
      linkedinUrl: this.linkedinUrl().trim(),
      portfolioUrl: this.portfolioUrl().trim(),
      avatarMode: this.avatarMode(),
      avatarColor: this.avatarColorId(),
      avatarPreset: this.avatarPresetId(),
      avatarDataUrl: this.avatarDataUrl(),
      lowBalanceAlert: this.lowBalanceAlert(),
      emailNotifications: this.emailNotifications(),
      publicProfile: this.publicProfile(),
    });
    this.notice.set({ success: true, message: 'Ton profil a bien été enregistré.' });
  }

  async copyUserId(): Promise<void> {
    const id = this.auth.user()?.id;
    if (!id) return;
    try {
      await navigator.clipboard.writeText(id);
      this.copiedId.set(true);
      setTimeout(() => this.copiedId.set(false), 2000);
    } catch {
      this.copiedId.set(false);
    }
  }

  logout(): void {
    this.creditService.clearSummary();
    void this.auth.logout();
  }
}
