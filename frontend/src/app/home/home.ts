import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from '../security-telegram/auth.service';

@Component({
  selector: 'app-home',
  imports: [RouterLink],
  template: `
    @if (auth.user(); as user) {
      <h1>Bonjour {{ user.name }}</h1>
      <p>Vous êtes connecté à votre espace E-Bank.</p>
      <nav aria-label="Crédit">
        @if (user.roles.includes('CLIENT')) {
          <p><a routerLink="/credits/nouvelle-demande">Déposer une demande de crédit</a></p>
          <p><a routerLink="/credits/mes-demandes">Mes demandes de crédit</a></p>
        }
        @if (user.roles.includes('CONSEILLER')) {
          <p><a routerLink="/credits/traitement">Traiter les demandes de crédit</a></p>
        }
      </nav>
    } @else {
      <h1>Bienvenue sur E-Bank</h1>
      <p>Connectez-vous pour accéder à votre espace.</p>
    }
  `,
})
export class Home {
  protected readonly auth = inject(AuthService);
}
