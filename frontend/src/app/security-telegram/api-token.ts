import { EnvironmentProviders, makeEnvironmentProviders } from '@angular/core';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import {
  INCLUDE_BEARER_TOKEN_INTERCEPTOR_CONFIG,
  IncludeBearerTokenCondition,
  createInterceptorCondition,
  includeBearerTokenInterceptor,
} from 'keycloak-angular';
import { environment } from '../../environments/environment';

/** Ajoute le jeton, renouvelé si besoin, aux appels vers la Gateway et à aucun autre site. */
export function provideApiHttpClient(): EnvironmentProviders {
  const gateway = environment.apiUrl.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  return makeEnvironmentProviders([
    provideHttpClient(withInterceptors([includeBearerTokenInterceptor])),
    {
      provide: INCLUDE_BEARER_TOKEN_INTERCEPTOR_CONFIG,
      useValue: [
        createInterceptorCondition<IncludeBearerTokenCondition>({
          urlPattern: new RegExp(`^${gateway}/`),
        }),
      ],
    },
  ]);
}
