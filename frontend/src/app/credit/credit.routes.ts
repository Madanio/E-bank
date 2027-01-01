import { inject } from '@angular/core';
import { provideHttpClient } from '@angular/common/http';
import { CanActivateFn, Router, Routes } from '@angular/router';
import { AuthService, Role } from '../security-telegram/auth.service';
import { CreditApi } from './credit-api';

function creditRole(role: Role): CanActivateFn {
  return async () => {
    const auth = inject(AuthService);
    const router = inject(Router);
    if (!auth.available()) return router.parseUrl('/');
    const user = auth.user();
    if (!user) {
      await auth.login();
      return false;
    }
    return user.roles.includes(role) || router.parseUrl('/');
  };
}

export const CREDIT_ROUTES: Routes = [
  {
    path: '',
    providers: [provideHttpClient(), CreditApi],
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'mes-demandes' },
      {
        path: 'nouvelle-demande', title: 'Demande de crédit - E-Bank',
        canActivate: [creditRole('CLIENT')],
        loadComponent: () => import('./credit-form').then(m => m.CreditForm),
      },
      {
        path: 'mes-demandes', title: 'Mes demandes de crédit - E-Bank',
        canActivate: [creditRole('CLIENT')],
        loadComponent: () => import('./my-credits').then(m => m.MyCredits),
      },
      {
        path: 'traitement', title: 'Traitement des crédits - E-Bank',
        canActivate: [creditRole('CONSEILLER')],
        loadComponent: () => import('./credit-review').then(m => m.CreditReview),
      },
    ],
  },
];
