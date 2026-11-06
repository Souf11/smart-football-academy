import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { PaymentService } from '../../core/services/payment.service';
import { PaymentStatus } from '../../core/models/payment.model';
import { PageHeaderComponent } from '../../shared/ui/page-header/page-header.component';
import { IconComponent } from '../../shared/ui/icon/icon.component';
import { StatusPillComponent, PillTone } from '../../shared/ui/status-pill/status-pill.component';

type Filter = 'toutes' | PaymentStatus;

const FILTERS: { key: Filter; label: string }[] = [
  { key: 'toutes', label: 'Toutes' },
  { key: 'payee', label: 'Payées' },
  { key: 'en_attente', label: 'En attente' },
  { key: 'en_retard', label: 'En retard' },
];

const STATUS_META: Record<PaymentStatus, { label: string; tone: PillTone; icon: string }> = {
  payee: { label: 'Payée', tone: 'success', icon: 'check' },
  en_attente: { label: 'En attente', tone: 'warning', icon: 'clock' },
  en_retard: { label: 'En retard', tone: 'danger', icon: 'alert-circle' },
};

@Component({
  selector: 'sfa-payments',
  standalone: true,
  imports: [CommonModule, PageHeaderComponent, IconComponent, StatusPillComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sfa-page-header eyebrow="Cotisations · octobre 2026" title="Paiements">
      <button type="button" class="btn-secondary">
        <sfa-icon name="download" [size]="16" />
        Exporter Excel
      </button>
      <button type="button" class="btn-primary">
        <sfa-icon name="plus" [size]="16" />
        Enregistrer un paiement
      </button>
    </sfa-page-header>

    <div class="grid grid-cols-1 gap-5 sm:grid-cols-3">
      <div class="card">
        <p class="text-sm text-night-900/55">Encaissé</p>
        <p class="mt-2 font-display text-4xl font-bold text-night-900">{{ paymentService.summary().collected | number }} MAD</p>
        <p class="mt-1 text-sm text-night-900/50">CMI et espèces confondus</p>
      </div>
      <div class="card">
        <p class="text-sm text-night-900/55">En attente</p>
        <p class="mt-2 font-display text-4xl font-bold text-night-900">{{ paymentService.summary().pending | number }} MAD</p>
        <p class="mt-1 text-sm text-night-900/50">Échéances à venir</p>
      </div>
      <div class="rounded-2xl bg-amber-50 p-6 shadow-card">
        <p class="text-sm text-amber-700/80">En retard</p>
        <p class="mt-2 font-display text-4xl font-bold text-amber-700">{{ paymentService.summary().overdue | number }} MAD</p>
        <button type="button" class="mt-1 text-sm font-semibold text-amber-700 underline">Relancer tout le monde</button>
      </div>
    </div>

    <div class="card mt-6">
      <div class="flex flex-wrap gap-2">
        @for (f of filters; track f.key) {
          <button
            type="button"
            (click)="filter.set(f.key)"
            class="rounded-full border px-4 py-1.5 text-sm font-semibold transition"
            [class]="filter() === f.key ? 'border-night-900 bg-night-900 text-white' : 'border-night-900/12 text-night-900/60 hover:border-night-900/30'"
          >
            {{ f.label }}
          </button>
        }
      </div>

      <div class="mt-5 overflow-x-auto">
        <table class="w-full min-w-[760px] border-collapse text-sm">
          <thead>
            <tr class="text-left text-xs font-semibold uppercase tracking-wide text-night-900/45">
              <th class="pb-3">Joueur</th>
              <th class="pb-3">Cotisation</th>
              <th class="pb-3">Échéance</th>
              <th class="pb-3">Montant</th>
              <th class="pb-3">Mode</th>
              <th class="pb-3">Statut</th>
              <th class="pb-3">Action</th>
            </tr>
          </thead>
          <tbody class="divide-y divide-night-900/6">
            @for (p of filteredPayments(); track p.id) {
              <tr>
                <td class="py-3.5">
                  <p class="font-semibold text-night-900">{{ p.playerName }}</p>
                  <p class="text-xs text-night-900/45">{{ p.category }}</p>
                </td>
                <td class="text-night-900/80">{{ p.planLabel }}</td>
                <td class="text-night-900/80">{{ p.dueDateLabel }}</td>
                <td class="font-semibold text-night-900">{{ p.amount | number }} MAD</td>
                <td class="text-night-900/80">{{ p.mode ?? '—' }}</td>
                <td><sfa-status-pill [label]="statusMeta[p.status].label" [tone]="statusMeta[p.status].tone" [icon]="statusMeta[p.status].icon" /></td>
                <td>
                  @switch (p.status) {
                    @case ('payee') {
                      <a href="javascript:void(0)" class="font-semibold text-pitch">Reçu PDF</a>
                    }
                    @case ('en_retard') {
                      <button type="button" (click)="paymentService.remind(p.id)" class="font-semibold text-rose-600">Relancer</button>
                    }
                    @default {
                      <button type="button" (click)="paymentService.registerPayment(p.id, 'CMI')" class="font-semibold text-pitch">Enregistrer</button>
                    }
                  }
                </td>
              </tr>
            } @empty {
              <tr>
                <td colspan="7" class="py-10 text-center text-night-900/40">Aucun paiement pour ce filtre.</td>
              </tr>
            }
          </tbody>
        </table>
      </div>

      <p class="mt-5 text-sm text-night-900/50">
        Les relances automatiques partent par e-mail, SMS ou WhatsApp selon les préférences du parent.
      </p>
    </div>
  `,
})
export class PaymentsComponent {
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
