import { Routes } from '@angular/router';
import { inject } from '@angular/core';
import { AuthService } from './services/auth.service';
import { WalletDashboardComponent } from './components/wallet-dashboard/wallet-dashboard.component';
import { TransactionsPageComponent } from './components/transactions-page/transactions-page.component';
import { HoldsPageComponent } from './components/holds-page/holds-page.component';
import { AdminPageComponent } from './components/admin-page/admin-page.component';

const adminGuard = () => inject(AuthService).isAdmin();

export const routes: Routes = [
  { path: '', redirectTo: 'dashboard', pathMatch: 'full' },
  { path: 'dashboard', component: WalletDashboardComponent },
  { path: 'transactions', component: TransactionsPageComponent },
  { path: 'holds', component: HoldsPageComponent },
  { path: 'admin', component: AdminPageComponent, canActivate: [adminGuard] },
  { path: '**', redirectTo: 'dashboard' }
];
