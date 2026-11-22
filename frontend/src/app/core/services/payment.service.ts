import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { forkJoin } from 'rxjs';
import { getAllPages } from '../api/api-page';
import { CardCheckout, InvoiceInput, ManualPaymentMode, PaymentEntry, PaymentSummary } from '../models/payment.model';

const URL = '/api/v1/payments';

@Injectable({ providedIn: 'root' })
export class PaymentService {
  private readonly http = inject(HttpClient);

  list(playerId: string) {
    const params = playerId ? new HttpParams().set('playerId', playerId) : new HttpParams();
    return forkJoin({
      rows: getAllPages<PaymentEntry>(this.http, URL, params),
      summary: this.http.get<PaymentSummary>(`${URL}/summary`, { params }),
    });
  }

  create(input: InvoiceInput) { return this.http.post<PaymentEntry>(URL, input); }

  settle(payment: PaymentEntry, mode: ManualPaymentMode, reference: string, key: string) {
    return this.http.post<PaymentEntry>(`${URL}/${payment.id}/settle`,
      { mode, reference, version: payment.version }, { headers: { 'Idempotency-Key': key } });
  }

  checkout(id: string) {
    return this.http.post<CardCheckout>(`${URL}/${id}/checkout`, {}, { headers: { 'Idempotency-Key': crypto.randomUUID() } });
  }

  cancel(id: string) { return this.http.delete<void>(`${URL}/${id}`); }

  receipt(id: string) { return this.http.get(`${URL}/${id}/receipt`, { responseType: 'blob' }); }

  export(playerId: string) {
    const params: Record<string, string> = { format: 'xlsx' };
    if (playerId) params['playerId'] = playerId;
    return this.http.get(`${URL}/export`, { params, responseType: 'blob' });
  }
}
