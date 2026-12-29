import { Component, OnInit, inject, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { Credit, CreditApi, STATUS_LABEL, creditError } from './credit-api';

@Component({
  imports: [DatePipe, DecimalPipe, RouterLink],
  selector: 'app-my-credits',
  styleUrl: './credit.css',
  template: `
    <section class="credit-page">
      <div class="credit-header">
        <h1>Mes demandes de crédit</h1>
        <a routerLink="/credits/nouvelle-demande" class="credit-button">Nouvelle demande</a>
      </div>
      <button class="secondary" type="button" [disabled]="loading()" (click)="load()">Actualiser</button>
      @if (loading()) { <p role="status">Chargement des demandes…</p> }
      @else if (error()) { <p role="alert" class="credit-error">{{ error() }}</p> }
      @else if (!credits().length) { <p>Aucune demande pour le moment.</p> }
      @else {
        <div class="credit-table">
          <table>
            <thead><tr><th>Référence</th><th>Montant</th><th>Durée</th><th>Canal</th>
              <th>Statut</th><th>Dépôt</th><th>Décision / motif</th></tr></thead>
            <tbody>
              @for (credit of credits(); track credit.reference) {
                <tr>
                  <td class="credit-ref">{{ credit.reference }}</td>
                  <td>{{ credit.amount | number:'1.2-2' }} MAD</td>
                  <td>{{ credit.durationMonths }} mois</td><td>{{ credit.channel === 'ANGULAR' ? 'Web' : 'Telegram' }}</td>
                  <td><span class="credit-status" [attr.data-status]="credit.status">{{ labels[credit.status] }}</span></td>
                  <td>{{ credit.submittedAt | date:'dd/MM/yyyy HH:mm' }}</td>
                  <td>{{ credit.decidedAt ? (credit.decidedAt | date:'dd/MM/yyyy HH:mm') : '—' }}
                    @if (credit.reason) { <p>{{ credit.reason }}</p> }
                  </td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      }
    </section>
  `,
})
export class MyCredits implements OnInit {
  private readonly api = inject(CreditApi);
  readonly labels = STATUS_LABEL;
  readonly credits = signal<Credit[]>([]);
  readonly loading = signal(false);
  readonly error = signal('');

  ngOnInit(): void { void this.load(); }
  async load(): Promise<void> {
    this.loading.set(true); this.error.set('');
    try { this.credits.set(await this.api.mine()); }
    catch (error) { this.error.set(creditError(error)); }
    finally { this.loading.set(false); }
  }
}
