import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService, Role } from './auth.service';

/**
 * Réserve une page à un rôle : `canActivate: [requireRole('CLIENT')]`.
 * Ce contrôle guide seulement l'utilisateur, la vraie protection est faite par les API.
 */
export function requireRole(role: Role): CanActivateFn {
  return async (_route, state) => {
    const auth = inject(AuthService);
    const router = inject(Router);

    if (!auth.available()) {
      return router.parseUrl('/');
    }
    const user = auth.user();
    if (!user) {
      await auth.login(state.url);
      return false;
    }
    return user.roles.includes(role) || router.parseUrl('/acces-refuse');
  };
}
