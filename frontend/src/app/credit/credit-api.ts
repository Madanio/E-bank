import { HttpClient, HttpErrorResponse, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import Keycloak from 'keycloak-js';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../environments/environment';

export type CreditStatus = 'EN_ATTENTE' | 'ACCEPTEE' | 'REFUSEE';
export type CreditChannel = 'ANGULAR' | 'TELEGRAM';
export type DecisionStatus = Exclude<CreditStatus, 'EN_ATTENTE'>;

export interface Credit {
  reference: string;
  customerId: string;
  amount: number;
  durationMonths: number;
  channel: CreditChannel;
  status: CreditStatus;
  reason: string | null;
  submittedAt: string;
  decidedAt: string | null;
}

export const STATUS_LABEL: Record<CreditStatus, string> = {
  EN_ATTENTE: 'En attente',
  ACCEPTEE: 'Acceptée',
  REFUSEE: 'Refusée',
};

// Compatible avec le socle main et la prochaine configuration Gateway de Madani.
const gateway = (environment as typeof environment & { apiUrl?: string }).apiUrl ?? 'http://localhost:8888';

@Injectable()
export class CreditApi {
  private readonly http = inject(HttpClient);
  private readonly keycloak = inject(Keycloak);
  private readonly url = gateway + '/credits';

  private async headers(): Promise<HttpHeaders> {
    if (!this.keycloak.authenticated) throw new Error('Connectez-vous à E-Bank.');
    await this.keycloak.updateToken(30);
    if (!this.keycloak.token) throw new Error('Session expirée. Reconnectez-vous.');
    return new HttpHeaders({ Authorization: 'Bearer ' + this.keycloak.token });
  }

  async submit(amount: number, durationMonths: number): Promise<Credit> {
    return firstValueFrom(this.http.post<Credit>(this.url, { amount, durationMonths }, { headers: await this.headers() }));
  }

  async mine(): Promise<Credit[]> {
    return firstValueFrom(this.http.get<Credit[]>(this.url + '/me', { headers: await this.headers() }));
  }

  async all(): Promise<Credit[]> {
    return firstValueFrom(this.http.get<Credit[]>(this.url, { headers: await this.headers() }));
  }

  async decide(reference: string, status: DecisionStatus, reason: string): Promise<Credit> {
    return firstValueFrom(this.http.patch<Credit>(
      this.url + '/' + encodeURIComponent(reference) + '/decision',
      { status, reason }, { headers: await this.headers() },
    ));
  }
}

export function creditError(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    switch (error.status) {
      case 0: return 'Le service de crédit est indisponible.';
      case 400: return 'Vérifiez les informations saisies.';
      case 401: return 'Session expirée. Veuillez vous reconnecter.';
      case 403: return 'Vous ne disposez pas des droits nécessaires.';
      case 404: return 'Demande introuvable.';
      case 409: return 'Cette demande a déjà été traitée. Actualisez la liste.';
      default: return 'Une erreur est survenue. Réessayez.';
    }
  }
  return error instanceof Error ? error.message : 'Une erreur est survenue.';
}
