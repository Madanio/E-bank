import { CurrencyPipe } from '@angular/common';
import { httpResource } from '@angular/common/http';
import { Component } from '@angular/core';
import { environment } from '../../environments/environment';

interface Account {
  id: string;
  type: string;
  balance: number;
}

const TYPE_LABELS: Record<string, string> = {
  CURRENT_ACCOUNT: 'Compte courant',
  SAVING_ACCOUNT: 'Compte épargne',
};

@Component({
  imports: [CurrencyPipe],
  selector: 'app-accounts',
  template: `
    <h1>Mes comptes</h1>
    @if (accounts.isLoading()) {
      <p role="status">Chargement…</p>
    } @else if (accounts.hasValue()) {
      <table>
        <thead>
          <tr>
            <th scope="col">Type</th>
            <th scope="col">Numéro</th>
            <th scope="col" class="amount">Solde</th>
          </tr>
        </thead>
        <tbody>
          @for (account of accounts.value(); track account.id) {
            <tr>
              <td>{{ typeLabel(account.type) }}</td>
              <td class="identifier">{{ account.id }}</td>
              <td class="amount">{{ account.balance | currency: 'MAD' : 'DH' }}</td>
            </tr>
          } @empty {
            <tr>
              <td colspan="3">Vous n’avez pas encore de compte.</td>
            </tr>
          }
        </tbody>
      </table>
    } @else {
      <p class="alert" role="alert">Vos comptes n’ont pas pu être chargés.</p>
      <button type="button" (click)="accounts.reload()">Réessayer</button>
    }
  `,
})
export class Accounts {
  // La Gateway ne renvoie que les comptes du client désigné par le jeton
  protected readonly accounts = httpResource<Account[]>(() => `${environment.apiUrl}/accounts`);

  protected typeLabel(type: string): string {
    return TYPE_LABELS[type] ?? type;
  }
}
