import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { CreditPage } from './credit-page';
import { CreditPage as PageModel, HoldResponse, TransactionResponse, WalletSummaryResponse } from './credit.models';

const summaryOf = (changes: Partial<WalletSummaryResponse> = {}): WalletSummaryResponse => ({
  id: 1,
  userId: 'learner-1',
  availableBalance: 3,
  heldBalance: 1,
  totalBalance: 4,
  totalEarned: 4,
  totalSpent: 1,
  status: 'ACTIVE',
  lowBalance: false,
  lowBalanceThreshold: 1,
  activeHoldsCount: 1,
  createdAt: '2026-12-20T10:00:00',
  updatedAt: '2026-12-20T10:00:00',
  ...changes,
});

const holdOf = (changes: Partial<HoldResponse> = {}): HoldResponse => ({
  id: 10,
  exchangeId: 42,
  learnerUserId: 'learner-1',
  providerUserId: 'teacher-1',
  amount: 1,
  status: 'HELD',
  createdAt: '2026-12-20T10:05:00',
  resolvedAt: null,
  ...changes,
});

const txPage = (content: TransactionResponse[]): PageModel<TransactionResponse> => ({
  content,
  totalElements: content.length,
  totalPages: 1,
  size: 10,
  number: 0,
  first: true,
  last: true,
});

describe('CreditPage', () => {
  let fixture: ComponentFixture<CreditPage>;
  let http: HttpTestingController;
  let roles: string[];

  const authStub = {
    user: signal({ id: 'learner-1', username: 'molka', fullName: 'Molka Khlaifi', email: 'm@s.tn', initials: 'MK', roles: ['USER'] }),
    hasRole: (role: string) => roles.includes(role),
  };

  const start = (userRoles: string[] = ['USER']) => {
    roles = userRoles;
    fixture = TestBed.createComponent(CreditPage);
    fixture.detectChanges();
  };

  const text = () => (fixture.nativeElement as HTMLElement).textContent!.replace(/\s+/g, ' ');

  beforeEach(() => {
    roles = ['USER'];
    TestBed.configureTestingModule({
      imports: [CreditPage],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: authStub },
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('affiche le résumé portefeuille, les réservations et masque l’onglet Administration pour un membre', () => {
    start(['USER']);

    http.expectOne('/api/credits/me/summary').flush(summaryOf({ lowBalance: true, availableBalance: 1 }));
    http.expectOne('/api/credits/me/holds').flush([holdOf()]);
    fixture.detectChanges();

    expect(text()).toContain('Mon portefeuille');
    expect(text()).toContain('Solde faible');
    expect(text()).toContain('Échange n° 42');
    expect(text()).not.toContain('Administration');
  });

  it('affiche l’onglet Administration pour ADMIN et credit_admin', () => {
    start(['ADMIN']);
    http.expectOne('/api/credits/me/summary').flush(summaryOf());
    http.expectOne('/api/credits/me/holds').flush([]);
    fixture.detectChanges();

    expect(text()).toContain('Administration');
  });

  it('un membre voit ses crédits bloqués sans pouvoir les libérer ni les rembourser à la main', () => {
    start(['USER']);
    http.expectOne('/api/credits/me/summary').flush(summaryOf());
    http.expectOne('/api/credits/me/holds').flush([holdOf()]);
    fixture.detectChanges();

    const labels = [...(fixture.nativeElement as HTMLElement).querySelectorAll('button')].map(b => b.textContent!.trim());
    expect(text()).toContain('Crédits bloqués');
    expect(labels).not.toContain('Libérer');
    expect(labels).not.toContain('Rembourser');
    expect(labels).not.toContain('Vérifier');
  });

  it('un administrateur peut libérer une réservation avec confirmation', () => {
    start(['ADMIN']);
    http.expectOne('/api/credits/me/summary').flush(summaryOf());
    http.expectOne('/api/credits/me/holds').flush([holdOf()]);
    fixture.detectChanges();

    const releaseBtn = [...(fixture.nativeElement as HTMLElement).querySelectorAll('button')]
      .find(b => b.textContent!.trim() === 'Libérer')!;
    releaseBtn.click();
    fixture.detectChanges();
    expect(text()).toContain('Transférer les crédits à l’enseignant ?');

    const confirmBtn = [...(fixture.nativeElement as HTMLElement).querySelectorAll('button')]
      .find(b => b.textContent!.trim() === 'Confirmer')!;
    confirmBtn.click();
    const req = http.expectOne('/api/credits/holds/42/release');
    expect(req.request.method).toBe('POST');
    req.flush(holdOf({ status: 'RELEASED', resolvedAt: '2026-12-20T11:00:00' }));

    http.expectOne('/api/credits/me/summary').flush(summaryOf({ heldBalance: 0, activeHoldsCount: 0 }));
    http.expectOne('/api/credits/me/holds').flush([holdOf({ status: 'RELEASED' })]);
    fixture.detectChanges();
    expect(text()).toContain('ont été transférés');
  });

  it('charge l’onglet Historique des transactions', () => {
    start(['USER']);
    http.expectOne('/api/credits/me/summary').flush(summaryOf());
    http.expectOne('/api/credits/me/holds').flush([]);
    fixture.detectChanges();

    const historyTab = (fixture.nativeElement as HTMLElement).querySelector('#credit-tab-history') as HTMLButtonElement;
    historyTab.click();
    fixture.detectChanges();

    http.expectOne('/api/credits/me/transactions?page=0&size=10').flush(
      txPage([
        {
          id: 1,
          walletId: 1,
          exchangeId: null,
          type: 'WELCOME_BONUS',
          amount: 3,
          balanceAfter: 3,
          status: 'COMPLETED',
          description: 'Bonus de bienvenue SkillSwap',
          createdAt: '2026-12-20T09:00:00',
        },
      ]),
    );
    fixture.detectChanges();
    expect(text()).toContain('Bonus de bienvenue SkillSwap');
    expect(text()).toContain('+3 cr');
  });
});
