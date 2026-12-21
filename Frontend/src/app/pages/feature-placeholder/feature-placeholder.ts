import { Component, inject } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';

@Component({
  selector: 'app-feature-placeholder',
  imports: [RouterLink],
  template: `
    <section class="card placeholder">
      <span class="placeholder-symbol" aria-hidden="true">✳</span>
      <h1 class="page-title">{{ route.snapshot.data['title'] }}</h1>
      <p>{{ route.snapshot.data['description'] }}</p>
      <p class="development-note">Cette interface sera intégrée par le membre responsable.</p>
      <a routerLink="/" class="button button-primary">← Retour à l'accueil</a>
    </section>
  `,
  styles: `
    .placeholder { min-height: 380px; display: grid; justify-items: start;
      align-content: center; gap: 16px; padding: clamp(24px, 5vw, 60px); }
    .placeholder p { margin: 0; max-width: 55ch; line-height: 1.55; }
    .placeholder-symbol { display: grid; place-items: center; width: 60px; height: 60px;
      background: var(--color-lime); border-radius: 16px; font-size: 2rem; }
    .development-note { color: var(--color-muted); font-size: .95rem; }
  `,
})
export class FeaturePlaceholder {
  readonly route = inject(ActivatedRoute);
}
