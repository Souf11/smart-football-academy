import { Component, computed, inject, signal } from '@angular/core';
import { IonBackButton, IonButtons, IonContent, IonHeader, IonTitle, IonToolbar } from '@ionic/angular/standalone';
import { firstValueFrom, tap } from 'rxjs';
import { apiError } from '../../core/api/api';
import { RequestState } from '../../core/api/request-state';
import { dateKey, dateLabel } from '../../core/date';
import { PaymentEntry, PaymentSummary } from '../../core/models/payment.model';
import { Player } from '../../core/models/player.model';
import { AuthService } from '../../core/services/auth.service';
import { PaymentService } from '../../core/services/payment.service';
import { PlayerService } from '../../core/services/player.service';
import { RequestStatusComponent } from '../../shared/ui/request-status/request-status.component';

const FILTERS = { all: 'Toutes', PAID: 'Payées', PENDING: 'En attente', OVERDUE: 'En retard', CANCELLED: 'Annulées' };
type Filter = keyof typeof FILTERS;

@Component({
  selector: 'sfa-payments',
  standalone: true,
  imports: [IonHeader, IonToolbar, IonTitle, IonButtons, IonBackButton, IonContent, RequestStatusComponent],
  template: `
    <ion-header class="ion-no-border">
      <ion-toolbar color="light">
        <ion-buttons slot="start"><ion-back-button defaultHref="/tabs/plus" text="" /></ion-buttons>
        <ion-title>Paiements</ion-title>
      </ion-toolbar>
    </ion-header>
    <ion-content>
      <main class="grid gap-4 px-4 py-4">
        @if (!available()) {
          <p class="text-sm">Votre rôle ne donne pas accès aux cotisations.</p>
        } @else {
          <sfa-request-status [loading]="players.loading()" [error]="players.error()" (retry)="ionViewWillEnter()" />
          @if (players.value(); as options) {
            @if (options.length || admin()) {
              <label class="grid gap-1 text-sm font-semibold">
                Joueur
                <select class="input-field" [value]="selected() ?? ''" (change)="select($any($event.target).value)">
                  @if (admin()) { <option value="" [selected]="!selected()">Tous les joueurs</option> }
                  @for (player of options; track player.id) {
                    <option [value]="player.id" [selected]="selected() === player.id">{{ player.firstName }} {{ player.lastName }}</option>
                  }
                </select>
              </label>
            } @else {
              <p class="text-sm">Aucun joueur rattaché à votre compte.</p>
            }
          }
          <sfa-request-status [loading]="ledger.loading()" [error]="ledger.error()" (retry)="select(selected())" />
          @if (ledger.value(); as data) {
            <div class="card grid grid-cols-3 gap-3 text-sm">
              <div>Encaissé <strong class="block">{{ money(data.summary.collected, data.summary.currency) }}</strong></div>
              <div>En attente <strong class="block">{{ money(data.summary.pending, data.summary.currency) }}</strong></div>
              <div>En retard <strong class="block">{{ money(data.summary.overdue, data.summary.currency) }}</strong></div>
            </div>
            <label class="grid gap-1 text-sm font-semibold">
              Statut
              <select class="input-field" [value]="filter()" (change)="filter.set($any($event.target).value)">
                @for (option of filterOptions; track option) { <option [value]="option">{{ filters[option] }}</option> }
              </select>
            </label>
            @if (error(); as message) { <p class="text-sm text-red-700" role="alert">{{ message }}</p> }
            <ul class="card divide-y divide-night-900/10">
              @for (entry of filtered(); track entry.id) {
                <li class="grid gap-2 py-3">
                  <div class="flex justify-between gap-3">
                    <div>
                      <p class="font-semibold">{{ entry.planLabel }}</p>
                      <p class="text-sm">{{ playerNames().get(entry.playerId) }}</p>
                      <p class="text-sm">{{ dueDate(entry.dueDate) }} · {{ statusLabel(entry) }}</p>
                    </div>
                    <p class="shrink-0 text-sm font-semibold">{{ money(entry.amount, entry.currency) }}</p>
                  </div>
                  @if (entry.status === 'PAID') {
                    <button type="button" class="justify-self-start text-sm font-semibold text-pitch" [disabled]="downloading()" (click)="download(entry)">Télécharger le reçu</button>
                  }
                </li>
              } @empty { <li class="py-3 text-sm">Aucune cotisation pour ce filtre.</li> }
            </ul>
          }
        }
      </main>
    </ion-content>
  `,
})
export class PaymentsPage {
  private readonly service = inject(PaymentService);
  private readonly playerService = inject(PlayerService);
  private readonly auth = inject(AuthService);
  readonly admin = computed(() => this.auth.hasRole('admin'));
  readonly available = computed(() => this.auth.hasRole('admin', 'parent', 'player'));
  readonly players = new RequestState<Player[]>();
  readonly ledger = new RequestState<{ entries: PaymentEntry[]; summary: PaymentSummary }>();
  readonly selected = signal<string | null>(null);
  readonly error = signal<string | null>(null);
  readonly downloading = signal(false);
  readonly filter = signal<Filter>('all');
  readonly filters = FILTERS;
  readonly filterOptions = Object.keys(FILTERS) as Filter[];
  readonly playerNames = computed(() => new Map((this.players.value() ?? []).map((player) => [player.id, `${player.firstName} ${player.lastName}`])));
  readonly filtered = computed(() => (this.ledger.value()?.entries ?? []).filter((entry) => this.filter() === 'all' || this.filter() === this.statusOf(entry)));

  ionViewWillEnter(): void {
    if (!this.available()) return;
    this.ledger.reset();
    const players = this.admin() ? this.playerService.list() : this.playerService.listAssigned();
    this.players.load(players.pipe(tap((players) => {
      const selected = players.some((player) => player.id === this.selected()) ? this.selected() : null;
      this.select(selected ?? (this.admin() ? null : players[0]?.id ?? null));
    })));
  }

  select(id: string | null): void {
    this.selected.set(id || null);
    if (id || this.admin()) this.ledger.load(this.service.ledger(id || null));
    else this.ledger.reset();
  }

  money(amount: number, currency: string): string {
    return new Intl.NumberFormat('fr-FR', { style: 'currency', currency }).format(amount);
  }

  dueDate(date: string): string {
    return dateLabel(date + 'T12:00:00');
  }

  statusLabel(entry: PaymentEntry): string {
    return { PAID: 'Payée', PENDING: 'En attente', OVERDUE: 'En retard', CANCELLED: 'Annulée' }[this.statusOf(entry)];
  }

  async download(entry: PaymentEntry): Promise<void> {
    if (this.downloading()) return;
    this.error.set(null);
    this.downloading.set(true);
    try {
      const blob = await firstValueFrom(this.service.receipt(entry.id));
      const url = URL.createObjectURL(blob);
      const download = document.createElement('a');
      download.href = url;
      download.download = `recu-${entry.id}.pdf`;
      download.click();
      setTimeout(() => URL.revokeObjectURL(url), 30_000);
    } catch (error) {
      this.error.set(apiError(error));
    } finally {
      this.downloading.set(false);
    }
  }

  private statusOf(entry: PaymentEntry): Exclude<Filter, 'all'> {
    return entry.status === 'PENDING' && entry.dueDate < dateKey(new Date()) ? 'OVERDUE' : entry.status;
  }
}
