import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { IonBackButton, IonButtons, IonContent, IonHeader, IonTitle, IonToolbar } from '@ionic/angular/standalone';
import { PaymentService } from '../../core/services/payment.service';
import { PaymentStatus } from '../../core/models/payment.model';

type Filter = 'toutes' | PaymentStatus;

const FILTERS: { key: Filter; label: string }[] = [
  { key: 'toutes', label: 'Toutes' },
  { key: 'payee', label: 'Payées' },
  { key: 'en_attente', label: 'En attente' },
  { key: 'en_retard', label: 'En retard' },
];

const STATUS_META: Record<PaymentStatus, { label: string; tone: string }> = {
  payee: { label: 'Payée', tone: 'bg-pitch-50 text-pitch-700' },
  en_attente: { label: 'En attente', tone: 'bg-amber-50 text-amber-700' },
  en_retard: { label: 'En retard', tone: 'bg-rose-50 text-rose-600' },
};

@Component({
  selector: 'sfa-payments',
  standalone: true,
  imports: [CommonModule, IonHeader, IonToolbar, IonTitle, IonButtons, IonBackButton, IonContent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ion-header class="ion-no-border">
      <ion-toolbar color="light">
        <ion-buttons slot="start">
          <ion-back-button defaultHref="/tabs/plus" text=""></ion-back-button>
        </ion-buttons>
        <ion-title class="font-display text-xl font-bold uppercase">Paiements</ion-title>
      </ion-toolbar>
    </ion-header>

    <ion-content [fullscreen]="true">
      <div class="flex flex-col gap-3 px-4 py-4">
        <div class="grid grid-cols-3 gap-2.5">
          <div class="card p-3">
            <p class="text-[11px] text-night-900/55">Encaissé</p>
            <p class="mt-1 font-display text-lg font-bold text-night-900">{{ paymentService.summary().collected | number }}</p>
          </div>
          <div class="card p-3">
            <p class="text-[11px] text-night-900/55">En attente</p>
            <p class="mt-1 font-display text-lg font-bold text-night-900">{{ paymentService.summary().pending | number }}</p>
          </div>
          <div class="rounded-2xl bg-amber-50 p-3 shadow-sm">
            <p class="text-[11px] text-amber-700/80">En retard</p>
            <p class="mt-1 font-display text-lg font-bold text-amber-700">{{ paymentService.summary().overdue | number }}</p>
          </div>
        </div>

        <div class="flex gap-2 overflow-x-auto pb-1">
          @for (f of filters; track f.key) {
            <button
              type="button"
              (click)="filter.set(f.key)"
              class="shrink-0 rounded-full border px-4 py-1.5 text-sm font-semibold transition"
              [class]="filter() === f.key ? 'border-night-900 bg-night-900 text-white' : 'border-night-900/12 text-night-900/60'"
            >
              {{ f.label }}
            </button>
          }
        </div>

        <div class="card p-0">
          <div class="flex flex-col divide-y divide-night-900/6">
            @for (p of filteredPayments(); track p.id) {
              <div class="flex items-center justify-between gap-3 px-4 py-3.5">
                <div class="min-w-0 flex-1">
                  <p class="truncate font-semibold text-night-900">{{ p.playerName }}</p>
                  <p class="text-xs text-night-900/45">{{ p.planLabel }} · {{ p.dueDateLabel }}</p>
                </div>
                <div class="shrink-0 text-right">
                  <p class="font-semibold text-night-900">{{ p.amount | number }} MAD</p>
                  <span class="mt-1 inline-block rounded-full px-2 py-0.5 text-[10px] font-semibold" [class]="statusMeta[p.status].tone">
                    {{ statusMeta[p.status].label }}
                  </span>
                </div>
              </div>
            } @empty {
              <p class="px-4 py-10 text-center text-sm text-night-900/40">Aucun paiement pour ce filtre.</p>
            }
          </div>
        </div>

        <p class="pb-6 text-sm text-night-900/50">
          Les relances automatiques partent par e-mail, SMS ou WhatsApp selon les préférences du parent.
        </p>
      </div>
    </ion-content>
  `,
})
export class PaymentsPage {
  readonly paymentService = inject(PaymentService);
  readonly filters = FILTERS;
  readonly statusMeta = STATUS_META;
  readonly filter = signal<Filter>('toutes');

  readonly filteredPayments = computed(() => {
    const filter = this.filter();
    const all = this.paymentService.payments();
    return filter === 'toutes' ? all : all.filter((p) => p.status === filter);
  });
}
