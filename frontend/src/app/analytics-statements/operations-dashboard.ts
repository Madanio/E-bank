import { CurrencyPipe } from '@angular/common';
import { HttpClient, HttpErrorResponse, httpResource } from '@angular/common/http';
import { Component, DestroyRef, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../environments/environment';

interface Totals {
  accountId: string;
  period: string;
  count: number;
  totalDebit: number;
  totalCredit: number;
}

interface Account {
  id: string;
  balance: number;
}

type Period = 'DAY' | 'MONTH';

const REFRESH_SECONDS = 3;

@Component({
  imports: [CurrencyPipe],
  selector: 'app-operations-dashboard',
  styleUrl: './operations-dashboard.css',
  templateUrl: './operations-dashboard.html',
})
export class OperationsDashboard {
  private readonly http = inject(HttpClient);

  protected readonly period = signal<Period>('DAY');
  protected readonly totals = httpResource<Totals[]>(
    () => `${environment.apiUrl}/analytics/operations?period=${this.period()}`,
  );
  protected readonly accounts = httpResource<Account[]>(() => `${environment.apiUrl}/accounts`);
  protected readonly busy = signal(false);
  protected readonly message = signal('');
  protected readonly error = signal('');

  constructor() {
    const timer = setInterval(() => this.totals.reload(), REFRESH_SECONDS * 1000);
    inject(DestroyRef).onDestroy(() => clearInterval(timer));
  }

  protected async record(event: Event): Promise<void> {
    event.preventDefault();
    const form = event.target as HTMLFormElement;
    const data = new FormData(form);
    this.busy.set(true);
    this.message.set('');
    this.error.set('');
    try {
      await firstValueFrom(
        this.http.post(`${environment.apiUrl}/operations`, {
          accountId: data.get('accountId'),
          type: data.get('type'),
          amount: Number(data.get('amount')),
        }),
      );
      this.message.set('Opération enregistrée.');
      form.reset();
      this.accounts.reload();
    } catch (e) {
      this.error.set(
        e instanceof HttpErrorResponse && e.status === 409
          ? 'Solde insuffisant.'
          : 'L’opération a été refusée ou le service ne répond pas.',
      );
    } finally {
      this.busy.set(false);
    }
  }
}
