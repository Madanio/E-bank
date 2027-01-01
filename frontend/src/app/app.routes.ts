import { Routes } from '@angular/router';
import { Home } from './home/home';

export const routes: Routes = [
  { path: '', component: Home, title: 'E-Bank' },
  { path: 'credits', loadChildren: () => import('./credit/credit.routes').then(m => m.CREDIT_ROUTES) },
  { path: '**', redirectTo: '' },
];
