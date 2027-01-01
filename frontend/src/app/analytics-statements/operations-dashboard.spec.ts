import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { environment } from '../../environments/environment';
import { OperationsDashboard } from './operations-dashboard';

const DAY = `${environment.apiUrl}/analytics/operations?period=DAY`;
const ACCOUNTS = `${environment.apiUrl}/accounts`;
const row = (count: number) => [
  { accountId: 'compte-1', period: '2027-01-01', count, totalDebit: 0, totalCredit: 10 },
];

describe('OperationsDashboard', () => {
  let fixture: ComponentFixture<OperationsDashboard>;
  let http: HttpTestingController;

  beforeEach(() => {
    vi.useFakeTimers({ toFake: ['setInterval', 'clearInterval'] });
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(OperationsDashboard);
    fixture.detectChanges();
  });

  afterEach(() => vi.useRealTimers());

  async function settle() {
    await new Promise((resolve) => setTimeout(resolve));
    fixture.detectChanges();
  }

  async function answer(url: string, body: object) {
    http.expectOne(url).flush(body);
    await settle();
  }

  const cells = () =>
    [...(fixture.nativeElement as HTMLElement).querySelectorAll('tbody td')].map((cell) =>
      cell.textContent?.trim(),
    );

  it('actualise les chiffres sans recharger la page, puis s’arrête', async () => {
    await answer(ACCOUNTS, []);
    await answer(DAY, row(1));
    expect(cells()[2]).toBe('1');

    vi.advanceTimersByTime(3000);
    await settle();
    await answer(DAY, row(2));
    expect(cells()[2]).toBe('2');

    fixture.destroy();
    vi.advanceTimersByTime(30000);
    http.verify();
  });
});
