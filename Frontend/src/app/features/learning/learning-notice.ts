import { Component, ElementRef, effect, inject, input, output } from '@angular/core';
import { ExchangeIcon } from '../exchange/exchange-icon';

export interface Notice {
  readonly success: boolean;
  readonly message: string;
}

/** Résultat d'une action ; reçoit le focus pour amener l'utilisateur au message. */
@Component({
  selector: 'app-learning-notice',
  imports: [ExchangeIcon],
  host: { tabindex: '-1', '[attr.role]': "notice().success ? 'status' : 'alert'" },
  template: `
    <div class="card notice" [class.card-lime]="notice().success" [class.failure]="!notice().success">
      <app-exchange-icon [name]="notice().success ? 'check' : 'alert'" />
      <p>{{ notice().message }}</p>
      <button class="button button-secondary" type="button" (click)="closed.emit()">Fermer</button>
    </div>
  `,
  styles: `
    :host { display: block; scroll-margin-top: 96px; }
    .notice { display: flex; flex-wrap: wrap; align-items: center; gap: var(--space-3); padding: var(--space-4) var(--space-5); }
    p { flex: 1 1 220px; margin: 0; font-weight: 650; line-height: 1.5; }
    .failure { border-color: var(--color-danger); }
    .failure app-exchange-icon { color: var(--color-danger); }
  `,
})
export class LearningNotice {
  readonly notice = input.required<Notice>();
  readonly closed = output<void>();

  constructor() {
    const host = inject<ElementRef<HTMLElement>>(ElementRef);
    effect(() => {
      this.notice();
      host.nativeElement.focus();
    });
  }
}
