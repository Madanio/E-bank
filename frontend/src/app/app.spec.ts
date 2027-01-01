import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { KEYCLOAK_EVENT_SIGNAL, KeycloakEvent, KeycloakEventType } from 'keycloak-angular';
import Keycloak from 'keycloak-js';
import { App } from './app';
import { routes } from './app.routes';

describe('App', () => {
  const events = signal<KeycloakEvent>({ type: KeycloakEventType.Ready });
  let keycloak: {
    authenticated: boolean;
    tokenParsed?: object;
    login: ReturnType<typeof vi.fn>;
    logout: ReturnType<typeof vi.fn>;
  };

  beforeEach(() => {
    events.set({ type: KeycloakEventType.Ready });
    keycloak = { authenticated: false, login: vi.fn(), logout: vi.fn() };
    TestBed.configureTestingModule({
      imports: [App],
      providers: [
        provideRouter(routes),
        { provide: Keycloak, useValue: keycloak },
        { provide: KEYCLOAK_EVENT_SIGNAL, useValue: events },
      ],
    });
  });

  function signIn(...roles: string[]) {
    keycloak.authenticated = true;
    keycloak.tokenParsed = { name: 'Client Un', realm_access: { roles } };
  }

  async function render() {
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;
    return { fixture, element, button: () => element.querySelector('button') };
  }

  it('propose la connexion à un visiteur', async () => {
    const { button } = await render();
    expect(button()?.textContent).toBe('Se connecter');
    button()?.click();
    expect(keycloak.login).toHaveBeenCalledWith({ redirectUri: location.href });
  });

  it('affiche le nom et le rôle, puis déconnecte vers l’accueil', async () => {
    signIn('CLIENT', 'offline_access');
    const { element, button } = await render();
    expect(element.querySelector('.name')?.textContent).toBe('Client Un');
    expect(element.querySelector('.role')?.textContent).toBe('Client');
    expect(button()?.textContent).toBe('Se déconnecter');
    button()?.click();
    expect(keycloak.logout).toHaveBeenCalledWith({ redirectUri: document.baseURI });
  });

  it('affiche le rôle conseiller', async () => {
    signIn('CONSEILLER');
    const { element } = await render();
    expect(element.querySelector('.role')?.textContent).toBe('Conseiller');
    expect([...element.querySelectorAll('nav a')].map((a) => a.textContent?.trim())).toEqual([
      'Clients',
      'Opérations',
    ]);
  });

  it('revient à l’état déconnecté quand la session se termine', async () => {
    signIn('CLIENT');
    const { fixture, element, button } = await render();
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl');
    keycloak.authenticated = false;
    keycloak.tokenParsed = undefined;
    events.set({ type: KeycloakEventType.AuthLogout });
    await fixture.whenStable();
    expect(element.querySelector('.name')).toBeNull();
    expect(navigate).toHaveBeenCalledWith('/');
    expect(button()?.textContent).toBe('Se connecter');
  });

  it('prévient quand Keycloak ne répond pas', async () => {
    events.set({ type: KeycloakEventType.KeycloakAngularInit });
    const { element, button } = await render();
    expect(element.querySelector('[role=alert]')?.textContent).toContain('Keycloak');
    expect(button()).toBeNull();
  });
});
