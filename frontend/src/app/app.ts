import { Component, computed, inject } from '@angular/core';
import { RouterLink, RouterOutlet } from '@angular/router';
import { AuthService } from './security-telegram/auth.service';

@Component({
  imports: [RouterLink, RouterOutlet],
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
}
