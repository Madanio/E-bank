import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DecimalPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { CreditApi, Credit, creditError } from './credit-api';

@Component({
  imports: [FormsModule, DecimalPipe, RouterLink],
  selector: 'app-credit-form',
  styleUrl: './credit.css',
  template: `
    <section class="credit-page">
      <a routerLink="/credits/mes-demandes">← Mes demandes</a>
      <h1>Nouvelle demande de crédit</h1>
      @if (created(); as credit) {
        <div class="credit-success" role="status">
          <h2>Demande enregistrée</h2>
          <p>Référence : <strong>{{ credit.reference }}</strong></p>
          <p>Statut : <strong>En attente</strong></p>
          <a routerLink="/credits/mes-demandes">Suivre mes demandes</a>
          <button type="button" class="secondary" (click)="reset()">Nouvelle demande</button>
        </div>
      } @else {
        <form class="credit-panel" #form="ngForm" (ngSubmit)="prepare()">
          <label for="amount">Montant (MAD)</label>
          <input id="amount" name="amount" type="number" min="0.01" max="9999999999999.99"
            step="0.01" required [(ngModel)]="amount" [disabled]="busy() || confirming()">
          <label for="duration">Durée (mois)</label>
          <input id="duration" name="duration" type="number" min="1" max="360"
            step="1" required [(ngModel)]="duration" [disabled]="busy() || confirming()">

          @if (confirming()) {
            <div class="credit-summary">
              <h2>Confirmer votre demande</h2>
              <p>Montant : {{ amount | number:'1.2-2' }} MAD · Durée : {{ duration }} mois</p>
              <button type="button" (click)="confirm()" [disabled]="busy()">
                {{ busy() ? 'Enregistrement…' : 'Confirmer le dépôt' }}
              </button>
              <button type="button" class="secondary" (click)="confirming.set(false)" [disabled]="busy()">Modifier</button>
            </div>
          } @else {
            <button type="submit" [disabled]="form.invalid || !valid()">Continuer</button>
          }
          @if (error()) { <p role="alert" class="credit-error">{{ error() }}</p> }
        </form>
      }
    </section>
  `,
})
export class CreditForm {
  private readonly api = inject(CreditApi);
  amount: number | null = null;
  duration: number | null = null;
  readonly confirming = signal(false);
  readonly busy = signal(false);
  readonly error = signal('');
  readonly created = signal<Credit | null>(null);

  valid(): boolean {
    return this.amount !== null && Number.isFinite(this.amount) &&
      this.amount >= 0.01 && this.amount <= 9999999999999.99 &&
      Math.abs(Math.round(this.amount * 100) - this.amount * 100) < 0.001 &&
      this.duration !== null && Number.isInteger(this.duration) && this.duration >= 1 && this.duration <= 360;
  }

  prepare(): void {
    if (this.valid() && !this.busy()) { this.error.set(''); this.confirming.set(true); }
  }

  async confirm(): Promise<void> {
    if (!this.confirming() || !this.valid() || this.busy() || this.amount === null || this.duration === null) return;
    this.busy.set(true);
    this.error.set('');
    try { this.created.set(await this.api.submit(this.amount, this.duration)); }
    catch (error) { this.error.set(creditError(error)); }
    finally { this.busy.set(false); }
  }

  reset(): void {
    this.amount = null; this.duration = null;
    this.confirming.set(false); this.created.set(null); this.error.set('');
  }
}
