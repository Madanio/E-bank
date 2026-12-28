import { httpResource } from '@angular/common/http';
import { Component } from '@angular/core';
import { environment } from '../../environments/environment';

interface Customer {
  id: number;
  name: string;
  email: string | null;
}

@Component({
  selector: 'app-customers',
  template: `
    <h1>Clients</h1>
    @if (customers.isLoading()) {
      <p role="status">Chargement…</p>
    } @else if (customers.hasValue()) {
      <table>
        <thead>
          <tr>
            <th scope="col">Nom</th>
            <th scope="col">E-mail</th>
          </tr>
        </thead>
        <tbody>
          @for (customer of customers.value(); track customer.id) {
            <tr>
              <td>{{ customer.name }}</td>
              <td class="identifier">{{ customer.email }}</td>
            </tr>
          } @empty {
            <tr>
              <td colspan="2">Aucun client.</td>
            </tr>
          }
        </tbody>
      </table>
    } @else {
      <p class="alert" role="alert">Les clients n’ont pas pu être chargés.</p>
      <button type="button" (click)="customers.reload()">Réessayer</button>
    }
  `,
})
export class Customers {
  protected readonly customers = httpResource<Customer[]>(() => `${environment.apiUrl}/customers`);
}
