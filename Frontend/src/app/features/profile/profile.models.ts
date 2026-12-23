export type AvatarMode = 'initials' | 'preset' | 'upload';

export type AvatarColorId = 'lavender' | 'lime' | 'peach' | 'primary' | 'ink';

export interface AvatarColorOption {
  readonly id: AvatarColorId;
  readonly label: string;
  readonly background: string;
  readonly foreground: string;
}

export interface AvatarPresetOption {
  readonly id: string;
  readonly label: string;
  readonly symbol: string;
}

export type AvailabilityOption =
  | 'Flexible'
  | 'En semaine (soir)'
  | 'Week-ends'
  | 'Sur rendez-vous';

export interface ProfileData {
  readonly displayName: string;
  readonly headline: string;
  readonly bio: string;
  readonly city: string;
  readonly languages: readonly string[];
  readonly availability: AvailabilityOption;
  readonly linkedinUrl: string;
  readonly portfolioUrl: string;
  readonly avatarMode: AvatarMode;
  readonly avatarColor: AvatarColorId;
  readonly avatarPreset: string;
  readonly avatarDataUrl: string | null;
  readonly lowBalanceAlert: boolean;
  readonly emailNotifications: boolean;
  readonly publicProfile: boolean;
  readonly updatedAt: string | null;
}

export const AVATAR_COLORS: readonly AvatarColorOption[] = [
  { id: 'lavender', label: 'Lavande', background: 'var(--color-lavender)', foreground: 'var(--color-ink)' },
  { id: 'lime', label: 'Lime', background: 'var(--color-lime)', foreground: 'var(--color-ink)' },
  { id: 'peach', label: 'Pêche', background: 'var(--color-peach)', foreground: 'var(--color-ink)' },
  { id: 'primary', label: 'Indigo', background: 'var(--color-primary)', foreground: '#ffffff' },
  { id: 'ink', label: 'Encre', background: 'var(--color-ink)', foreground: '#ffffff' },
];

export const AVATAR_PRESETS: readonly AvatarPresetOption[] = [
  { id: 'spark', label: 'Étincelle', symbol: '✦' },
  { id: 'orbit', label: 'Orbite', symbol: '◎' },
  { id: 'star', label: 'Astérisque', symbol: '✳' },
  { id: 'bolt', label: 'Éclair', symbol: '⚡' },
  { id: 'compass', label: 'Boussole', symbol: '◈' },
  { id: 'leaf', label: 'Créatif', symbol: '✿' },
  { id: 'wave', label: 'Onde', symbol: '∿' },
  { id: 'rocket', label: 'Élan', symbol: '▲' },
];

export const AVAILABILITY_OPTIONS: readonly AvailabilityOption[] = [
  'Flexible',
  'En semaine (soir)',
  'Week-ends',
  'Sur rendez-vous',
];

export const SUGGESTED_LANGUAGES: readonly string[] = [
  'Français',
  'Anglais',
  'Arabe',
  'Espagnol',
  'Allemand',
  'Italien',
];

export const DEFAULT_PROFILE: ProfileData = {
  displayName: '',
  headline: '',
  bio: '',
  city: '',
  languages: ['Français'],
  availability: 'Flexible',
  linkedinUrl: '',
  portfolioUrl: '',
  avatarMode: 'initials',
  avatarColor: 'lavender',
  avatarPreset: 'spark',
  avatarDataUrl: null,
  lowBalanceAlert: true,
  emailNotifications: true,
  publicProfile: true,
  updatedAt: null,
};

export function findAvatarColor(id: AvatarColorId): AvatarColorOption {
  return AVATAR_COLORS.find(c => c.id === id) ?? AVATAR_COLORS[0];
}

export function findAvatarPreset(id: string): AvatarPresetOption {
  return AVATAR_PRESETS.find(p => p.id === id) ?? AVATAR_PRESETS[0];
}
