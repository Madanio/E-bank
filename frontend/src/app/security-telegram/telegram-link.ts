import { DatePipe } from '@angular/common';
import { HttpClient, httpResource } from '@angular/common/http';
import { Component, computed, effect, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../environments/environment';

interface LinkStatus {
  linked: boolean;
  telegramName: string | null;
  linkedAt: string | null;
}

interface LinkCode {
  code: string;
  expiresAt: string;
}

const LINK_URL = `${environment.apiUrl}/telegram/link`;
const POLLING_SECONDS = 3;

@Component({
  imports: [DatePipe],
  selector: 'app-telegram-link',
  styleUrl: './telegram-link.css',
  templateUrl: './telegram-link.html',
})
export class TelegramLink {
  private readonly http = inject(HttpClient);
  private readonly now = signal(Date.now());

  protected readonly status = httpResource<LinkStatus>(() => LINK_URL);
  protected readonly code = signal<LinkCode | null>(null);
  protected readonly busy = signal(false);
  protected readonly failed = signal(false);

  protected readonly secondsLeft = computed(() => {
    const code = this.code();
    return code ? Math.max(0, Math.ceil((Date.parse(code.expiresAt) - this.now()) / 1000)) : 0;
  });
  protected readonly timeLeft = computed(() => {
    const seconds = this.secondsLeft();
    return `${Math.floor(seconds / 60)} min ${String(seconds % 60).padStart(2, '0')} s`;
  });
  /** Ouvre directement le bot avec le code, si son nom est configuré. */
  protected readonly botUrl = computed(() => {
    const code = this.code();
    return environment.telegramBot && code
      ? `https://t.me/${environment.telegramBot}?start=${code.code}`
      : null;
  });

  constructor() {
    // Tant qu'un code est affiché : compte à rebours, et détection de l'association faite par le bot
    effect((onCleanup) => {
      if (!this.code()) {
        return;
      }
      let ticks = 0;
      const timer = setInterval(() => {
        this.now.set(Date.now());
        if (this.secondsLeft() === 0) {
          clearInterval(timer);
        }
        if (++ticks % POLLING_SECONDS === 0 || this.secondsLeft() === 0) {
          this.status.reload();
        }
      }, 1000);
      onCleanup(() => clearInterval(timer));
    });
    effect(() => {
      if (this.status.hasValue() && this.status.value().linked) {
        this.code.set(null);
      }
    });
  }

  protected requestCode(): Promise<void> {
    return this.run(async () => {
      const code = await firstValueFrom(this.http.post<LinkCode>(`${LINK_URL}/code`, null));
      this.now.set(Date.now());
      this.code.set(code);
    });
  }

  protected unlink(): Promise<void> {
    return this.run(async () => {
      await firstValueFrom(this.http.delete(LINK_URL));
      this.status.set({ linked: false, telegramName: null, linkedAt: null });
    });
  }

  private async run(action: () => Promise<void>): Promise<void> {
    this.busy.set(true);
    this.failed.set(false);
    try {
      await action();
    } catch {
      this.failed.set(true);
    } finally {
      this.busy.set(false);
    }
  }
}
