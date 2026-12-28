import { Component, computed, effect, inject } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from './security-telegram/auth.service';

@Component({
  imports: [RouterLink, RouterLinkActive, RouterOutlet],
  selector: 'app-root',
  styleUrl: './app.css',
  templateUrl: './app.html',
})
export class App {
  protected readonly auth = inject(AuthService);
  protected readonly roleLabel = computed(() =>
    this.auth
      .user()
      ?.roles.map((role) => (role === 'CONSEILLER' ? 'Conseiller' : 'Client'))
      .join(', '),
  );

  constructor() {
    const router = inject(Router);
    let wasSignedIn = false;
    // Session terminée, même depuis un autre onglet : ne pas laisser de données bancaires à l'écran
    effect(() => {
      const signedIn = this.auth.user() !== null;
      if (wasSignedIn && !signedIn) {
        router.navigateByUrl('/');
      }
      wasSignedIn = signedIn;
    });
  }
}
