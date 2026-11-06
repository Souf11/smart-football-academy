export type PaymentStatus = 'payee' | 'en_attente' | 'en_retard';
export type PaymentMode = 'CMI' | 'Espèces' | null;

export interface PaymentEntry {
  id: string;
  playerId: string;
  playerName: string;
  category: string;
  planLabel: string;
  dueDateLabel: string;
  amount: number;
  mode: PaymentMode;
  status: PaymentStatus;
}

export interface PaymentSummary {
  collected: number;
  pending: number;
  overdue: number;
}
