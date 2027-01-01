import { DOCUMENT, Injectable, computed, inject } from '@angular/core';
import { KEYCLOAK_EVENT_SIGNAL, KeycloakEventType } from 'keycloak-angular';
import Keycloak from 'keycloak-js';

export type Role = 'CLIENT' | 'CONSEILLER';

export interface User {
  name: string;
  roles: Role[];
}

const ROLES: Role[] = ['CLIENT', 'CONSEILLER'];

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly keycloak = inject(Keycloak);
  private readonly events = inject(KEYCLOAK_EVENT_SIGNAL);
  private readonly document = inject(DOCUMENT);

  /** Faux si Keycloak n'a pas répondu au démarrage de l'application. */
  readonly available = computed(() => this.events().type !== KeycloakEventType.KeycloakAngularInit);

  /** Utilisateur connecté, ou null. Recalculé à chaque événement Keycloak. */
  readonly user = computed<User | null>(() => {
    this.events();
    const token = this.keycloak.tokenParsed;
    if (!this.keycloak.authenticated || !token) {
      return null;
    }
    return {
      name: token['name'] ?? token['preferred_username'] ?? '',
      roles: ROLES.filter((role) => token.realm_access?.roles.includes(role)),
    };
  });

  /** Redirige vers la page de connexion Keycloak, puis revient à `path` (page actuelle par défaut). */
  login(path = this.document.location.href): Promise<void> {
    return this.keycloak.login({ redirectUri: new URL(path, this.document.baseURI).href });
  }

  /** Ferme aussi la session Keycloak, puis revient à l'accueil. */
  logout(): Promise<void> {
    return this.keycloak.logout({ redirectUri: this.document.baseURI });
  }
}
