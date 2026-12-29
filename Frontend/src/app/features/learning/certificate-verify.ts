import { Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute } from '@angular/router';
import { ExchangeState } from '../exchange/exchange-state';
import { formatDate } from '../exchange/exchange.models';
import { CertificateVerification } from './learning.models';
import { LearningService, learningError } from './learning.service';

type Verification =
  | { readonly state: 'idle' | 'loading' | 'unknown' }
  | { readonly state: 'error'; readonly message: string }
  | { readonly state: 'ready'; readonly value: CertificateVerification };

/** Page publique : vérifier un certificat par son code, sans connexion. */
@Component({
  selector: 'app-certificate-verify',
  imports: [ExchangeState],
  template: `
    <section class="stack">
      <div>
        <h1 class="page-title">Vérifier un certificat</h1>
        <p class="muted">Saisis le code indiqué sur le certificat pour contrôler son authenticité.</p>
      </div>
      <form class="card row" (submit)="$event.preventDefault(); verify(code.value)">
        <div class="field text">
          <label class="field-label" for="code">Code du certificat</label>
          <input #code class="input" id="code" autocomplete="off" placeholder="LRN-2026-XXXXXX" [value]="initialCode">
        </div>
        <button class="button button-primary" type="submit" [disabled]="verification().state === 'loading'">Vérifier</button>
      </form>

      @let current = verification();
      @switch (current.state) {
        @case ('loading') { <app-exchange-state kind="loading" heading="Vérification…" [rows]="1" /> }
        @case ('unknown') {
          <app-exchange-state kind="error" heading="Certificat introuvable" message="Aucun certificat SkillSwap ne porte ce code. Vérifie la saisie." />
        }
        @case ('error') { <app-exchange-state kind="error" heading="La vérification a échoué" [message]="current.message" /> }
        @case ('ready') {
          @let certificate = current.value;
          <article class="card certificate" role="status" [class.card-lime]="certificate.valid" [class.revoked]="!certificate.valid">
            <span class="badge" [class.badge-info]="certificate.valid" [class.badge-danger]="!certificate.valid">
              {{ certificate.valid ? 'Certificat authentique et valide' : 'Certificat révoqué' }}</span>
            <h2 class="section-title">{{ certificate.skillName || 'Compétence n° ' + certificate.skillId }}</h2>
            <dl>
              <div><dt>Code</dt><dd>{{ certificate.code }}</dd></div>
              <div><dt>Score</dt><dd>{{ certificate.score }} %</dd></div>
              @if (certificate.badgeCode) { <div><dt>Badge</dt><dd>{{ certificate.badgeCode }}</dd></div> }
              <div><dt>Délivré le</dt><dd>{{ formatDate(certificate.issuedAt) }}</dd></div>
              @if (certificate.revokedAt) { <div><dt>Révoqué le</dt><dd>{{ formatDate(certificate.revokedAt) }}</dd></div> }
            </dl>
          </article>
        }
      }
    </section>
  `,
  styleUrl: './learning-shared.scss',
  styles: `
    :host { max-width: 760px; margin-inline: auto; }
    form.row { align-items: end; }
    .page-title + p { margin-top: var(--space-2); }
    .certificate { display: grid; justify-items: start; gap: var(--space-4); }
    .revoked { background: var(--color-peach); border: 0; }
    dl { display: flex; flex-wrap: wrap; gap: var(--space-4) var(--space-6); margin: 0; }
    dt { font-size: .84rem; opacity: .75; }
    dd { margin: 0; font-weight: 700; overflow-wrap: anywhere; }
  `,
})
export class CertificateVerify {
  private readonly api = inject(LearningService);
  private readonly destroyRef = inject(DestroyRef);

  readonly initialCode = inject(ActivatedRoute).snapshot.paramMap.get('code') ?? '';
  readonly verification = signal<Verification>({ state: 'idle' });
  readonly formatDate = formatDate;

  constructor() {
    if (this.initialCode) this.verify(this.initialCode);
  }

  verify(value: string): void {
    const code = value.trim().toUpperCase();
    if (!code || this.verification().state === 'loading') return;
    this.verification.set({ state: 'loading' });
    this.api.verifyCertificate(code).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: certificate => this.verification.set({ state: 'ready', value: certificate }),
      error: error => this.verification.set(
        error instanceof HttpErrorResponse && error.status === 404
          ? { state: 'unknown' }
          : { state: 'error', message: learningError(error) }),
    });
  }
}
