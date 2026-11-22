export type PaymentStatus = 'PAID' | 'PENDING' | 'OVERDUE' | 'CANCELLED';
export type PaymentMode = 'CASH' | 'BANK_TRANSFER' | 'YOUCANPAY';
export type ManualPaymentMode = Exclude<PaymentMode, 'YOUCANPAY'>;

export interface InvoiceInput {
  playerId: string;
  clientReference: string;
  planLabel: string;
  dueDate: string;
  amount: number;
  recipientEmail: string | null;
}

export interface PaymentEntry extends Omit<InvoiceInput, 'recipientEmail'> {
  id: string;
  currency: string;
  mode: PaymentMode | null;
  status: PaymentStatus;
  version: number;
}

export interface PaymentSummary {
  currency: string;
  collected: number;
  pending: number;
  overdue: number;
}

export interface CardCheckout {
  paymentId: string;
  token: string;
  publicKey: string;
  sandbox: boolean;
}
