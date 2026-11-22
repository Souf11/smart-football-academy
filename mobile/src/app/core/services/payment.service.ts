import { Injectable, inject } from '@angular/core';
import { forkJoin } from 'rxjs';
import { Api } from '../api/api';
import { PaymentEntry, PaymentSummary } from '../models/payment.model';

@Injectable({ providedIn: 'root' })
export class PaymentService {
  private readonly api = inject(Api);

  ledger(playerId: string | null) {
    const params: Record<string, string> = playerId ? { playerId } : {};
    return forkJoin({
      entries: this.api.list<PaymentEntry>('/payments', params),
      summary: this.api.get<PaymentSummary>('/payments/summary', params),
    });
  }

  receipt(id: string) {
    return this.api.download(`/payments/${id}/receipt`);
  }
}
