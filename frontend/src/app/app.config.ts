import { ApplicationConfig, provideBrowserGlobalErrorListeners } from '@angular/core';
import { provideRouter } from '@angular/router';
import { provideKeycloak } from 'keycloak-angular';
import { environment } from '../environments/environment';
import { routes } from './app.routes';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideKeycloak({
      config: environment.keycloak,
      initOptions: {
        // Retrouve une session existante sans obliger le visiteur à se connecter
        onLoad: 'check-sso',
        silentCheckSsoRedirectUri: new URL('silent-check-sso.html', document.baseURI).href,
        pkceMethod: 'S256',
      },
    }),
    provideRouter(routes),
  ],
};
