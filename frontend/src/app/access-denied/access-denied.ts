import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';

@Component({
  imports: [RouterLink],
  selector: 'app-access-denied',
  template: `
    <h1>Accès refusé</h1>
    <p>Votre compte n’a pas le rôle nécessaire pour ouvrir cette page.</p>
    <a routerLink="/">Retour à l’accueil</a>
  `,
})
export class AccessDenied {}
