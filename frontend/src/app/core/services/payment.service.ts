import { Injectable, computed, signal } from '@angular/core';
import { Observable, of } from 'rxjs';
import { delay } from 'rxjs/operators';
import { PaymentEntry, PaymentStatus, PaymentSummary } from '../models/payment.model';

const PAYMENTS: PaymentEntry[] = [
  { id: 'pay1', playerId: 'p1', playerName: 'Youssef El Amrani', category: 'U15', planLabel: 'Mensuelle · octobre', dueDateLabel: '5 oct.', amount: 500, mode: 'CMI', status: 'payee' },
  { id: 'pay2', playerId: 'p2', playerName: 'Anas Bennani', category: 'U15', planLabel: 'Mensuelle · octobre', dueDateLabel: '5 oct.', amount: 500, mode: 'Espèces', status: 'payee' },
  { id: 'pay3', playerId: 'p5', playerName: 'Mehdi Alaoui', category: 'U15', planLabel: 'Mensuelle · octobre', dueDateLabel: '5 oct.', amount: 500, mode: null, status: 'en_retard' },
  { id: 'pay4', playerId: 'p4', playerName: 'Omar Tazi', category: 'U15', planLabel: 'Mensuelle · novembre', dueDateLabel: '5 nov.', amount: 500, mode: null, status: 'en_attente' },
  { id: 'pay5', playerId: 'p6', playerName: 'Rayan Chraibi', category: 'U15', planLabel: 'Trimestrielle · T4', dueDateLabel: '15 nov.', amount: 1350, mode: null, status: 'en_attente' },
  { id: 'pay6', playerId: 'p7', playerName: 'Adam Idrissi', category: 'U15', planLabel: 'Mensuelle · octobre', dueDateLabel: '5 oct.', amount: 500, mode: 'CMI', status: 'payee' },
];

@Injectable({ providedIn: 'root' })
export class PaymentService {
  private readonly _payments = signal<PaymentEntry[]>(PAYMENTS);
  readonly payments = this._payments.asReadonly();

  // Academy-wide aggregate for the current billing period, as returned by the
  // payments aggregation endpoint (independent of the detailed row list below,
  // which only covers the U15 roster currently displayed).
  private readonly _academySummary = signal<PaymentSummary>({ collected: 42500, pending: 18000, overdue: 7500 });
  readonly summary = computed<PaymentSummary>(() => this._academySummary());

  private readonly _overdueInvoiceCount = signal(3);
  readonly overdueInvoiceCount = this._overdueInvoiceCount.asReadonly();

  list(filter?: PaymentStatus | 'toutes'): Observable<PaymentEntry[]> {
    const result =
      !filter || filter === 'toutes' ? this._payments() : this._payments().filter((p) => p.status === filter);
    return of(result).pipe(delay(250));
  }

  registerPayment(id: string, mode: 'CMI' | 'Espèces'): void {
    const target = this._payments().find((p) => p.id === id);
    if (!target || target.status === 'payee') return;
    this._payments.update((list) => list.map((p) => (p.id === id ? { ...p, status: 'payee', mode } : p)));
    this._academySummary.update((s) => ({
      ...s,
      collected: s.collected + target.amount,
      pending: target.status === 'en_attente' ? Math.max(0, s.pending - target.amount) : s.pending,
      overdue: target.status === 'en_retard' ? Math.max(0, s.overdue - target.amount) : s.overdue,
    }));
  }

  remind(_id: string): void {
    // Simulated reminder dispatch — no state change needed for the demo.
  }
}
