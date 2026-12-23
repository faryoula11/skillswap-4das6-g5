import { Component, DestroyRef, ElementRef, HostListener, computed, effect, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router, RouterLink, RouterLinkActive, isActive } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { PRIMARY_NAV } from '../../core/navigation/navigation';
import { formatCredits } from '../../features/credit/credit.models';
import { CreditService } from '../../features/credit/credit.service';
import { ProfileService } from '../../features/profile/profile.service';

@Component({
  selector: 'app-navbar',
  imports: [RouterLink, RouterLinkActive],
  templateUrl: './navbar.html',
  styleUrl: './navbar.scss',
})
export class Navbar {
  readonly auth = inject(AuthService);
  private readonly creditService = inject(CreditService);
  readonly profileService = inject(ProfileService);
  private readonly router = inject(Router);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly destroyRef = inject(DestroyRef);

  readonly links = PRIMARY_NAV;
  readonly menuOpen = signal(false);
  readonly accountOpen = signal(false);
  readonly onProfile = isActive('/profil', this.router);

  readonly creditBadge = computed(() => {
    const summary = this.creditService.summary();
    return summary ? `${formatCredits(summary.availableBalance)} cr` : 'Crédits';
  });
  readonly profile = this.profileService.profile;
  readonly avatarColor = this.profileService.avatarColor;
  readonly avatarPreset = this.profileService.avatarPreset;
  readonly displayName = this.profileService.effectiveDisplayName;
  readonly displayInitials = this.profileService.initials;

  constructor() {
    effect(() => {
      if (this.auth.authenticated()) {
        if (!this.creditService.summary()) {
          try {
            this.creditService.getMySummary().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({ error: () => undefined });
          } catch {
            // HttpClient non fourni dans certains tests isolés du shell.
          }
        }
      } else {
        this.creditService.clearSummary();
      }
    });
  }

  toggleMenu(): void {
    this.menuOpen.update(open => !open);
    this.accountOpen.set(false);
  }
  toggleAccount(): void {
    this.accountOpen.update(open => !open);
    this.menuOpen.set(false);
  }
  login(): void {
    this.closeMenu();
    void this.auth.login(this.router.url);
  }
  logout(): void {
    this.closeMenu();
    this.creditService.clearSummary();
    void this.auth.logout();
  }
  @HostListener('document:click', ['$event'])
  closeAccountOutside(event: MouseEvent): void {
    if (!this.host.nativeElement.contains(event.target as Node)) this.accountOpen.set(false);
  }
  @HostListener('document:keydown.escape')
  closeMenu(): void {
    this.menuOpen.set(false);
    this.accountOpen.set(false);
  }
}
