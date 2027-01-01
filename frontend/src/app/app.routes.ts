import { Routes } from '@angular/router';
import { AccessDenied } from './access-denied/access-denied';
import { Home } from './home/home';
import { requireRole } from './security-telegram/role.guard';

export const routes: Routes = [
  { path: '', component: Home, title: 'E-Bank' },
  {
    path: 'mes-comptes',
    title: 'Mes comptes - E-Bank',
    canActivate: [requireRole('CLIENT')],
    loadComponent: () => import('./accounts/accounts').then((m) => m.Accounts),
  },
  {
    path: 'telegram',
    title: 'Mon compte Telegram - E-Bank',
    canActivate: [requireRole('CLIENT')],
    loadComponent: () => import('./security-telegram/telegram-link').then((m) => m.TelegramLink),
  },
  {
    path: 'clients',
    title: 'Clients - E-Bank',
    canActivate: [requireRole('CONSEILLER')],
    loadComponent: () => import('./customers/customers').then((m) => m.Customers),
  },
  {
    path: 'operations',
    title: 'Opérations en temps réel - E-Bank',
    canActivate: [requireRole('CONSEILLER')],
    loadComponent: () =>
      import('./analytics-statements/operations-dashboard').then((m) => m.OperationsDashboard),
  },
  { path: 'acces-refuse', component: AccessDenied, title: 'Accès refusé - E-Bank' },
  { path: '**', redirectTo: '' },
];
