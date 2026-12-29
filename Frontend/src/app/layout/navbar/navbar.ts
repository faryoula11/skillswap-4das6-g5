import { Component, ElementRef, HostListener, inject, signal } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, isActive } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { PRIMARY_NAV } from '../../core/navigation/navigation';

@Component({
  selector: 'app-navbar',
  imports: [RouterLink, RouterLinkActive],
  templateUrl: './navbar.html',
  styleUrl: './navbar.scss',
})
export class Navbar {
  readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  readonly links = PRIMARY_NAV;
  readonly menuOpen = signal(false);
  readonly accountOpen = signal(false);
  readonly onProfile = isActive('/profil', this.router);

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
