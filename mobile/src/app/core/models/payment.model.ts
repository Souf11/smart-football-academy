export interface PaymentEntry {
  id: string;
  playerId: string;
  planLabel: string;
  dueDate: string;
  amount: number;
  currency: string;
  status: 'PAID' | 'PENDING' | 'CANCELLED';
}

export interface PaymentSummary {
  collected: number;
  pending: number;
  overdue: number;
  currency: string;
}
