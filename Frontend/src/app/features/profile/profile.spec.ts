import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { ProfilePage } from './profile-page';

describe('ProfilePage', () => {
  let fixture: ComponentFixture<ProfilePage>;
  let http: HttpTestingController;

  const authStub = {
    user: signal({
      id: 'user-profile-1',
      username: 'molka',
      fullName: 'Molka Khlaifi',
      email: 'molka@skillswap.local',
      initials: 'MK',
      roles: ['USER', 'ADMIN'],
    }),
    authenticated: signal(true),
    hasRole: (role: string) => role === 'USER' || role === 'ADMIN',
    logout: () => Promise.resolve(),
  };

  const text = () => (fixture.nativeElement as HTMLElement).textContent!.replace(/\s+/g, ' ');

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      imports: [ProfilePage],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: authStub },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(ProfilePage);
    fixture.detectChanges();
    http.expectOne('/api/credits/me/summary').flush({
      id: 1,
      userId: 'user-profile-1',
      availableBalance: 3,
      heldBalance: 0,
      totalBalance: 3,
      totalEarned: 3,
      totalSpent: 0,
      status: 'ACTIVE',
      lowBalance: false,
      lowBalanceThreshold: 1,
      activeHoldsCount: 0,
      createdAt: '2026-12-20T10:00:00',
      updatedAt: '2026-12-20T10:00:00',
    });
    fixture.detectChanges();
  });

  afterEach(() => {
    http.verify();
    localStorage.clear();
  });

  it('affiche le profil utilisateur, le solde et les rôles', () => {
    expect(text()).toContain('Mon profil');
    expect(text()).toContain('Molka Khlaifi');
    expect(text()).toContain('3 cr');
    expect(text()).toContain('ADMIN');
  });

  it('permet de personnaliser et enregistrer un avatar symbole et la bio', () => {
    const customBtn = [...(fixture.nativeElement as HTMLElement).querySelectorAll('button')]
      .find(b => b.textContent!.includes('Personnaliser l’avatar'))!;
    customBtn.click();
    fixture.detectChanges();

    const presetModeBtn = [...(fixture.nativeElement as HTMLElement).querySelectorAll('button')]
      .find(b => b.textContent!.trim() === 'Symbole')!;
    presetModeBtn.click();
    fixture.detectChanges();

    const applyBtn = [...(fixture.nativeElement as HTMLElement).querySelectorAll('button')]
      .find(b => b.textContent!.trim() === 'Appliquer cet avatar')!;
    applyBtn.click();
    fixture.detectChanges();

    expect(text()).toContain('Ton avatar a été enregistré.');

    const bio = (fixture.nativeElement as HTMLElement).querySelector('#prof-bio') as HTMLTextAreaElement;
    bio.value = 'Passionnée de microservices et de design.';
    bio.dispatchEvent(new Event('input'));
    fixture.detectChanges();

    const saveBtn = [...(fixture.nativeElement as HTMLElement).querySelectorAll('button')]
      .find(b => b.textContent!.trim() === 'Enregistrer les modifications')!;
    saveBtn.click();
    fixture.detectChanges();

    expect(text()).toContain('Ton profil a bien été enregistré.');
    const stored = JSON.parse(localStorage.getItem('skillswap.profile.user-profile-1') ?? '{}');
    expect(stored.avatarMode).toBe('preset');
    expect(stored.bio).toBe('Passionnée de microservices et de design.');
  });

  it('permet d’ajouter et retirer une langue via les suggestions', () => {
    const addEnglish = [...(fixture.nativeElement as HTMLElement).querySelectorAll('button')]
      .find(b => b.textContent!.trim() === '+ Anglais')!;
    addEnglish.click();
    fixture.detectChanges();

    expect(fixture.componentInstance.languages()).toContain('Anglais');

    fixture.componentInstance.removeLanguage('Anglais');
    fixture.detectChanges();
    expect(fixture.componentInstance.languages()).not.toContain('Anglais');
  });
});
