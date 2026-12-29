import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Credit, CreditApi } from './credit-api';
import { CreditForm } from './credit-form';
import { CreditReview } from './credit-review';
import { MyCredits } from './my-credits';

const webCredit: Credit = {
  reference: 'CR-demo-web', customerId: 'client-1', amount: 25000,
  durationMonths: 24, channel: 'ANGULAR', status: 'EN_ATTENTE',
  submittedAt: '2026-12-29T12:00:00Z', reason: null, decidedAt: null,
};
const telegramCredit: Credit = { ...webCredit, reference: 'CR-demo-telegram', channel: 'TELEGRAM' };

describe('Parcours crédit', () => {
  const api = {
    submit: vi.fn(), mine: vi.fn(), all: vi.fn(), decide: vi.fn(),
  };

  beforeEach(() => {
    vi.resetAllMocks();
    api.submit.mockResolvedValue(webCredit);
    api.mine.mockResolvedValue([webCredit, telegramCredit]);
    api.all.mockResolvedValue([webCredit, telegramCredit]);
    api.decide.mockResolvedValue({ ...webCredit, status: 'ACCEPTEE', reason: 'Dossier complet',
      decidedAt: '2026-12-29T12:30:00Z' });
    TestBed.configureTestingModule({
      imports: [CreditForm, MyCredits, CreditReview],
      providers: [provideRouter([]), { provide: CreditApi, useValue: api }],
    });
  });

  it('ne dépose rien sans confirmation explicite', async () => {
    const component = TestBed.createComponent(CreditForm).componentInstance;
    component.amount = 25000;
    component.duration = 24;
    await component.confirm();
    expect(api.submit).not.toHaveBeenCalled();
    component.prepare();
    expect(component.confirming()).toBe(true);
    expect(api.submit).not.toHaveBeenCalled();
    await component.confirm();
    expect(api.submit).toHaveBeenCalledWith(25000, 24);
    expect(component.created()?.reference).toBe(webCredit.reference);
  });

  it('rejette un montant négatif et une durée non entière', () => {
    const component = TestBed.createComponent(CreditForm).componentInstance;
    component.amount = -5;
    component.duration = 12;
    component.prepare();
    expect(component.confirming()).toBe(false);
    component.amount = 1000;
    component.duration = 12.5;
    component.prepare();
    expect(component.confirming()).toBe(false);
    expect(api.submit).not.toHaveBeenCalled();
  });

  it('affiche les demandes issues des deux canaux', async () => {
    const fixture = TestBed.createComponent(MyCredits);
    fixture.detectChanges();
    await fixture.whenStable();
    await Promise.resolve();
    fixture.detectChanges();
    const content = (fixture.nativeElement as HTMLElement).textContent;
    expect(api.mine).toHaveBeenCalledOnce();
    expect(content).toContain(webCredit.reference);
    expect(content).toContain(telegramCredit.reference);
    expect(content).toContain('Telegram');
  });

  it('exige un motif et actualise le statut après décision', async () => {
    const fixture = TestBed.createComponent(CreditReview);
    const component = fixture.componentInstance;
    await component.load();
    component.select(webCredit);
    component.reason = '  ';
    await component.submit();
    expect(api.decide).not.toHaveBeenCalled();
    component.reason = ' Dossier complet ';
    await component.submit();
    expect(api.decide).toHaveBeenCalledWith(webCredit.reference, 'ACCEPTEE', 'Dossier complet');
    expect(component.credits()[0].status).toBe('ACCEPTEE');
    expect(component.selected()).toBeNull();
  });
});
