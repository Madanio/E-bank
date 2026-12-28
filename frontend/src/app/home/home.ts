import { Component, inject } from '@angular/core';
import { AuthService } from '../security-telegram/auth.service';

@Component({
  selector: 'app-home',
  template: `
    @if (auth.user(); as user) {
      <h1>Bonjour {{ user.name }}</h1>
      <p>Vous êtes connecté à votre espace E-Bank.</p>
    } @else {
      <h1>Bienvenue sur E-Bank</h1>
      <p>Connectez-vous pour accéder à votre espace.</p>
    }
  `,
})
export class Home {
  protected readonly auth = inject(AuthService);
}
