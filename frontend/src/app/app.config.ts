import { registerLocaleData } from '@angular/common';
import localeFr from '@angular/common/locales/fr';
import { ApplicationConfig, LOCALE_ID, provideBrowserGlobalErrorListeners } from '@angular/core';
import { provideRouter } from '@angular/router';
import { provideKeycloak } from 'keycloak-angular';
import { environment } from '../environments/environment';
import { routes } from './app.routes';
import { provideApiHttpClient } from './security-telegram/api-token';

registerLocaleData(localeFr);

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
    provideApiHttpClient(),
    provideRouter(routes),
    { provide: LOCALE_ID, useValue: 'fr' },
  ],
};
