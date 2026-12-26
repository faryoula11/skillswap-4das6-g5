import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { AuthService } from '../../core/auth/auth.service';
import { ProfileService } from '../profile/profile.service';
import { ForumNames } from './forum-names';

describe('ForumNames', () => {
  const user = signal<{ id: string; username: string; fullName: string } | null>(
    { id: 'me-1', username: 'learner', fullName: 'Learner Test' });

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [{ provide: AuthService, useValue: { user, authenticated: signal(true), hasRole: () => false } }],
    });
  });

  it('affiche le nom du profil pour tous les posts du membre connecté, quel que soit le nom enregistré', () => {
    const names = TestBed.inject(ForumNames);
    TestBed.inject(ProfileService).save({ displayName: 'Wiem J.' });
    expect(names.of('learner', 'me-1')).toBe('Wiem J.');
    expect(names.of(null, 'me-1')).toBe('Wiem J.');
  });

  it('sans nom de profil personnalisé, utilise le nom du compte Keycloak', () => {
    TestBed.tick();
    expect(TestBed.inject(ForumNames).of(null, 'me-1')).toBe('Learner Test');
  });

  it('garde le nom enregistré (ou le nom de secours) pour les autres membres', () => {
    const names = TestBed.inject(ForumNames);
    expect(names.of('Teacher', 'other-2')).toBe('Teacher');
    expect(names.of(null, 'abcdef123')).toBe('Membre abcdef');
  });
});
