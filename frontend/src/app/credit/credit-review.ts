import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DatePipe, DecimalPipe } from '@angular/common';
import { Credit, CreditApi, DecisionStatus, STATUS_LABEL, creditError } from './credit-api';

@Component({
  imports: [FormsModule, DatePipe, DecimalPipe],
  selector: 'app-credit-review',
  styleUrl: './credit.css',
  template: `
    <section class="credit-page">
      <div class="credit-header"><h1>Traitement des demandes</h1>
        <button class="secondary" type="button" [disabled]="busy() || loading()" (click)="load()">Actualiser</button>
      </div>
      @if (error()) { <p role="alert" class="credit-error">{{ error() }}</p> }
      @if (message()) { <p role="status" class="credit-success">{{ message() }}</p> }
      @if (selected(); as credit) {
        <form class="credit-panel" #form="ngForm" (ngSubmit)="submit()">
          <h2>Décision pour {{ credit.reference }}</h2>
          <p>{{ credit.amount | number:'1.2-2' }} MAD · {{ credit.durationMonths }} mois</p>
          <label for="decision">Décision</label>
          <select id="decision" name="decision" [(ngModel)]="decision" required>
            <option value="ACCEPTEE">Accepter</option><option value="REFUSEE">Refuser</option>
          </select>
          <label for="reason">Motif obligatoire</label>
          <textarea id="reason" name="reason" [(ngModel)]="reason" rows="4" required maxlength="1000"></textarea>
          <div class="credit-actions">
            <button type="submit" [disabled]="busy() || form.invalid || !reason.trim()">
              {{ busy() ? 'Enregistrement…' : 'Confirmer la décision' }}
            </button>
            <button type="button" class="secondary" [disabled]="busy()" (click)="cancel()">Annuler</button>
          </div>
        </form>
      }
      @if (loading()) { <p role="status">Chargement…</p> }
      @else if (!credits().length && !error()) { <p>Aucune demande.</p> }
      @else if (credits().length) {
        <div class="credit-table"><table>
          <thead><tr><th>Référence / client</th><th>Montant</th><th>Durée</th><th>Canal</th>
            <th>Dépôt</th><th>Statut</th><th>Décision</th></tr></thead>
          <tbody>
            @for (credit of credits(); track credit.reference) {
              <tr>
                <td class="credit-ref"><strong>{{ credit.reference }}</strong><small>{{ credit.customerId }}</small></td>
                <td>{{ credit.amount | number:'1.2-2' }} MAD</td><td>{{ credit.durationMonths }} mois</td>
                <td>{{ credit.channel }}</td><td>{{ credit.submittedAt | date:'dd/MM/yyyy HH:mm' }}</td>
                <td><span class="credit-status" [attr.data-status]="credit.status">{{ labels[credit.status] }}</span></td>
                <td>
                  @if (credit.status === 'EN_ATTENTE') {
                    <button type="button" class="secondary" [disabled]="busy()" (click)="select(credit)">Traiter</button>
                  } @else {
                    {{ credit.decidedAt | date:'dd/MM/yyyy HH:mm' }}<p>{{ credit.reason }}</p>
                  }
                </td>
              </tr>
            }
          </tbody>
        </table></div>
      }
    </section>
  `,
})
export class CreditReview implements OnInit {
  private readonly api = inject(CreditApi);
  readonly labels = STATUS_LABEL;
  readonly credits = signal<Credit[]>([]);
  readonly selected = signal<Credit | null>(null);
  readonly error = signal('');
  readonly message = signal('');
  readonly busy = signal(false);
  readonly loading = signal(false);
  decision: DecisionStatus = 'ACCEPTEE';
  reason = '';

  ngOnInit(): void { void this.load(); }
  async load(): Promise<void> {
    this.loading.set(true); this.error.set('');
    try { this.credits.set(await this.api.all()); }
    catch (error) { this.error.set(creditError(error)); }
    finally { this.loading.set(false); }
  }
  select(credit: Credit): void {
    this.decision = 'ACCEPTEE'; this.reason = ''; this.error.set(''); this.message.set('');
    this.selected.set(credit);
  }
  cancel(): void { this.selected.set(null); this.reason = ''; }
  async submit(): Promise<void> {
    const credit = this.selected();
    if (!credit || !this.reason.trim() || this.reason.length > 1000 || this.busy()) return;
    this.busy.set(true); this.error.set(''); this.message.set('');
    try {
      const updated = await this.api.decide(credit.reference, this.decision, this.reason.trim());
      this.credits.update(items => items.map(item => item.reference === updated.reference ? updated : item));
      this.message.set('Décision enregistrée : ' + this.labels[updated.status]);
      this.cancel();
    } catch (error) { this.error.set(creditError(error)); }
    finally { this.busy.set(false); }
  }
}
