import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { environment } from '../../environments/environment';
import { TelegramLink } from './telegram-link';

const URL = `${environment.apiUrl}/telegram/link`;
const NOT_LINKED = { linked: false, telegramName: null, linkedAt: null };
const LINKED = { linked: true, telegramName: 'Mohamed', linkedAt: '2026-12-28T10:00:00Z' };

describe('TelegramLink', () => {
  let fixture: ComponentFixture<TelegramLink>;
  let http: HttpTestingController;

  beforeEach(() => {
    vi.useFakeTimers({ toFake: ['setInterval', 'clearInterval', 'Date'] });
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(TelegramLink);
    fixture.detectChanges();
  });

  afterEach(() => {
    environment.telegramBot = '';
    vi.useRealTimers();
  });

  const text = () => (fixture.nativeElement as HTMLElement).textContent ?? '';
  const button = () => fixture.nativeElement.querySelector('button') as HTMLButtonElement | null;

  async function settle() {
    await new Promise((resolve) => setTimeout(resolve));
    fixture.detectChanges();
  }

  async function answer(method: string, url: string, body: object | null) {
    http.expectOne({ method, url }).flush(body);
    await settle();
  }

  async function tick(seconds: number) {
    vi.advanceTimersByTime(seconds * 1000);
    await settle();
  }

  async function showCode() {
    await answer('GET', URL, NOT_LINKED);
    button()?.click();
    await answer('POST', `${URL}/code`, {
      code: 'ABCDEFGH23',
      expiresAt: new Date(Date.now() + 600_000).toISOString(),
    });
  }

  it('affiche le code, puis l’association faite par le bot', async () => {
    await showCode();
    expect(text()).toContain('/start ABCDEFGH23');
    expect(text()).toContain('10 min 00 s');
    expect(fixture.nativeElement.querySelector('a')).toBeNull();

    await tick(3);
    expect(text()).toContain('9 min 57 s');
    await answer('GET', URL, LINKED);
    expect(text()).toContain('Mohamed');
    expect(text()).not.toContain('ABCDEFGH23');

    await tick(30);
    http.verify();
  });

  it('propose un nouveau code après expiration et arrête les vérifications', async () => {
    await showCode();
    await tick(600);
    http.match(URL).forEach((request) => !request.cancelled && request.flush(NOT_LINKED));
    await settle();
    expect(text()).toContain('Ce code a expiré');
    expect(text()).not.toContain('ABCDEFGH23');
    expect(button()?.textContent).toContain('Obtenir un nouveau code');
    await tick(30);
    http.verify();
  });

  it('supprime l’association', async () => {
    await answer('GET', URL, LINKED);
    button()?.click();
    await answer('DELETE', URL, null);
    expect(button()?.textContent).toContain('Obtenir un code');
  });

  it('signale un échec et permet de réessayer', async () => {
    await answer('GET', URL, NOT_LINKED);
    button()?.click();
    http.expectOne(`${URL}/code`).flush(null, { status: 500, statusText: 'Erreur' });
    await settle();
    expect(text()).toContain('L’opération a échoué');
    expect(button()?.disabled).toBe(false);
  });

  it('ouvre directement le bot quand son nom est configuré', async () => {
    environment.telegramBot = 'EbankDemoBot';
    await showCode();
    const link = fixture.nativeElement.querySelector('a') as HTMLAnchorElement;
    expect(link.href).toBe('https://t.me/EbankDemoBot?start=ABCDEFGH23');
  });

  it('arrête les vérifications quand on quitte la page', async () => {
    await showCode();
    fixture.destroy();
    await tick(30);
    http.verify();
  });
});
