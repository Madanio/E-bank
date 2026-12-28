import { HttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { KEYCLOAK_EVENT_SIGNAL, KeycloakEvent, KeycloakEventType } from 'keycloak-angular';
import Keycloak from 'keycloak-js';
import { environment } from '../../environments/environment';
import { routes } from '../app.routes';
import { provideApiHttpClient } from './api-token';

describe('Accès aux pages et aux API', () => {
  const events = signal<KeycloakEvent>({ type: KeycloakEventType.Ready });
  let keycloak: Record<string, unknown>;

  beforeEach(() => {
    events.set({ type: KeycloakEventType.Ready });
    keycloak = { authenticated: false, login: vi.fn(), updateToken: vi.fn() };
    TestBed.configureTestingModule({
      providers: [
        provideRouter(routes),
        provideApiHttpClient(),
        provideHttpClientTesting(),
        { provide: Keycloak, useValue: keycloak },
        { provide: KEYCLOAK_EVENT_SIGNAL, useValue: events },
      ],
    });
  });

  function signIn(role: string) {
    keycloak['authenticated'] = true;
    keycloak['token'] = 'ancien-jeton';
    keycloak['tokenParsed'] = { name: 'Test', realm_access: { roles: [role] } };
    keycloak['updateToken'] = vi.fn(async () => {
      keycloak['token'] = 'jeton-renouvelé';
      return true;
    });
  }

  async function open(url: string): Promise<string> {
    const router = TestBed.inject(Router);
    await router.navigateByUrl(url);
    return router.url;
  }

  it('ouvre à chaque rôle ses pages uniquement', async () => {
    signIn('CLIENT');
    expect(await open('/mes-comptes')).toBe('/mes-comptes');
    expect(await open('/clients')).toBe('/acces-refuse');
  });

  it('refuse les pages client au conseiller', async () => {
    signIn('CONSEILLER');
    expect(await open('/clients')).toBe('/clients');
    expect(await open('/mes-comptes')).toBe('/acces-refuse');
  });

  it('envoie un visiteur se connecter, puis le ramène à la page demandée', async () => {
    expect(await open('/mes-comptes')).toBe('/');
    expect(keycloak['login']).toHaveBeenCalledWith({
      redirectUri: new URL('/mes-comptes', document.baseURI).href,
    });
  });

  it('revient à l’accueil si Keycloak ne répond pas', async () => {
    events.set({ type: KeycloakEventType.KeycloakAngularInit });
    expect(await open('/clients')).toBe('/');
    expect(keycloak['login']).not.toHaveBeenCalled();
  });

  async function authorizationSentTo(url: string): Promise<string | null> {
    TestBed.inject(HttpClient).get(url).subscribe();
    await new Promise((resolve) => setTimeout(resolve));
    const { request } = TestBed.inject(HttpTestingController).expectOne(url);
    return request.headers.get('Authorization');
  }

  it('envoie le jeton renouvelé à la Gateway', async () => {
    signIn('CLIENT');
    expect(await authorizationSentTo(`${environment.apiUrl}/accounts`)).toBe(
      'Bearer jeton-renouvelé',
    );
  });

  it('n’envoie jamais le jeton à un autre site', async () => {
    signIn('CLIENT');
    for (const url of [
      'http://evil.example/accounts',
      `http://evil.example/?u=${environment.apiUrl}/`,
      `${environment.apiUrl}.evil.example/accounts`,
      `${environment.apiUrl}0/accounts`,
    ]) {
      expect(await authorizationSentTo(url), url).toBeNull();
    }
  });
});
