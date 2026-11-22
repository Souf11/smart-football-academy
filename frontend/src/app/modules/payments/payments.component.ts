import { DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, ElementRef, computed, inject, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { Observable, catchError, finalize, of, switchMap } from 'rxjs';
import { downloadFile, localDate, requestError, shortDate } from '../../core/api/feature-api';
import { ManualPaymentMode, PaymentEntry, PaymentMode, PaymentStatus, PaymentSummary } from '../../core/models/payment.model';
import { Player } from '../../core/models/player.model';
import { AuthService } from '../../core/services/auth.service';
import { PaymentService } from '../../core/services/payment.service';
import { PlayerService } from '../../core/services/player.service';
import { PageHeaderComponent } from '../../shared/ui/page-header/page-header.component';
import { PaymentElement, loadPaymentLibrary } from './youcan-pay';

const STATUSES: Record<PaymentStatus, string> = {
  PAID: 'Payée', PENDING: 'En attente', OVERDUE: 'En retard', CANCELLED: 'Annulée',
};

const MODES: Record<PaymentMode, string> = { CASH: 'Espèces', BANK_TRANSFER: 'Virement', YOUCANPAY: 'YouCan Pay' };

@Component({
  selector: 'sfa-payments',
  standalone: true,
  imports: [DecimalPipe, FormsModule, PageHeaderComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sfa-page-header title="Paiements">
      <button type="button" class="btn-secondary" [disabled]="busy() || (!isAdmin() && !playerId())" (click)="export()">Exporter Excel</button>
      @if (isAdmin()) {
        <button type="button" class="btn-primary" [disabled]="!players().length" (click)="createOpen.set(!createOpen())">
          {{ createOpen() ? 'Fermer' : 'Créer une cotisation' }}
        </button>
      }
    </sfa-page-header>

    <div class="mb-4 flex flex-wrap items-end gap-3">
      <label class="text-sm font-semibold">Joueur
        <select class="input-field mt-1 min-w-48" [ngModel]="playerId()" (ngModelChange)="changePlayer($event)" [disabled]="busy()">
          @if (isAdmin()) { <option value="">Tous les joueurs</option> }
          @if (!isAdmin() && !players().length) { <option value="">Aucun joueur associé</option> }
          @for (player of players(); track player.id) { <option [value]="player.id">{{ player.firstName }} {{ player.lastName }}</option> }
        </select>
      </label>
      <label class="text-sm font-semibold">Statut
        <select class="input-field mt-1" [ngModel]="filter()" (ngModelChange)="filter.set($event)">
          <option value="">Tous les statuts</option>
          @for (status of statusOptions; track status) { <option [value]="status">{{ labels[status] }}</option> }
        </select>
      </label>
      <button type="button" class="btn-secondary ml-auto" [disabled]="busy() || loading()" (click)="refresh()">Actualiser</button>
    </div>

    @if (error()) { <p class="mb-4 text-sm text-rose-700" role="alert">{{ error() }}</p> }
    @if (notice()) { <p class="mb-4 text-sm text-pitch-700" role="status">{{ notice() }}</p> }

    @if (createOpen() && isAdmin()) {
      <form class="card mb-4 grid gap-3 sm:grid-cols-2" #invoiceForm="ngForm" (ngSubmit)="create()">
        <label class="text-sm font-semibold">Joueur
          <select class="input-field mt-1" name="invoicePlayer" [(ngModel)]="draft.playerId" required>
            <option value="">Choisir un joueur</option>
            @for (player of players(); track player.id) { <option [value]="player.id">{{ player.firstName }} {{ player.lastName }}</option> }
          </select>
        </label>
        <label class="text-sm font-semibold">Libellé<input class="input-field mt-1" name="label" maxlength="200" [(ngModel)]="draft.planLabel" required /></label>
        <label class="text-sm font-semibold">Montant (MAD)<input class="input-field mt-1" type="number" name="amount" min="0.01" max="9999999999.99" step="0.01" [(ngModel)]="draft.amount" required /></label>
        <label class="text-sm font-semibold">Échéance<input class="input-field mt-1" type="date" name="date" [(ngModel)]="draft.dueDate" required /></label>
        <label class="text-sm font-semibold">E-mail du destinataire (facultatif)<input class="input-field mt-1" type="email" email name="email" [(ngModel)]="draft.email" maxlength="254" /></label>
        <button class="btn-primary self-end justify-self-start" type="submit" [disabled]="busy() || invoiceForm.invalid">Créer la cotisation</button>
      </form>
    }

    @if (settling(); as payment) {
      <form class="card mb-4" #settlementForm="ngForm" (ngSubmit)="settle(payment)">
        <h2 class="font-display text-xl font-bold">Enregistrer le règlement</h2>
        <p class="my-2 text-sm">{{ playerName(payment.playerId) }} · {{ payment.planLabel }} · {{ payment.amount | number:'1.2-2' }} {{ payment.currency }}</p>
        <div class="flex flex-wrap items-end gap-3">
          <label class="text-sm font-semibold">Mode
            <select class="input-field mt-1" name="mode" [(ngModel)]="settlementMode">
              <option value="CASH">Espèces</option><option value="BANK_TRANSFER">Virement</option>
            </select>
          </label>
          <label class="text-sm font-semibold">Référence
            <input class="input-field mt-1" name="reference" maxlength="120" [(ngModel)]="settlementReference" required />
          </label>
          <button class="btn-primary" type="submit" [disabled]="busy() || settlementForm.invalid">Enregistrer</button>
          <button class="btn-secondary" type="button" [disabled]="busy()" (click)="settling.set(null)">Fermer</button>
        </div>
      </form>
    }

    <section class="card mb-4" [hidden]="!checkoutId()">
      <h2 class="mb-3 font-display text-xl font-bold">Paiement par carte</h2>
      @if (sandbox()) { <p class="mb-2 text-sm">Mode test YouCan Pay</p> }
      @if (busy() && !cardReady()) { <p class="mb-2 text-sm" role="status">Chargement du formulaire…</p> }
      <div #cardContainer></div>
      <div class="mt-3 flex flex-wrap gap-2">
        <button type="button" class="btn-primary" [disabled]="busy() || !cardReady()" (click)="confirmCard()">Payer</button>
        <button type="button" class="btn-secondary" [disabled]="busy()" (click)="closeCard()">Fermer</button>
      </div>
    </section>

    @if (summary(); as totals) {
      <dl class="card mb-4 grid gap-4 sm:grid-cols-3">
        <div><dt class="text-sm text-night-900/65">Encaissé</dt><dd class="text-xl font-bold">{{ totals.collected | number:'1.2-2' }} {{ totals.currency }}</dd></div>
        <div><dt class="text-sm text-night-900/65">En attente</dt><dd class="text-xl font-bold">{{ totals.pending | number:'1.2-2' }} {{ totals.currency }}</dd></div>
        <div><dt class="text-sm text-night-900/65">En retard</dt><dd class="text-xl font-bold">{{ totals.overdue | number:'1.2-2' }} {{ totals.currency }}</dd></div>
      </dl>
    }

    <div class="card overflow-x-auto">
      @if (loading()) { <p class="text-sm text-night-900/65" role="status">Chargement des cotisations…</p> }
      @else {
        <table class="w-full min-w-[720px] text-sm">
          <thead><tr class="border-b text-left">
            <th class="pb-2">Joueur</th><th class="pb-2">Cotisation</th><th class="pb-2">Échéance</th>
            <th class="pb-2">Montant</th><th class="pb-2">Mode</th><th class="pb-2">Statut</th><th class="pb-2">Actions</th>
          </tr></thead>
          <tbody class="divide-y">
            @for (payment of filteredRows(); track payment.id) {
              <tr>
                <td class="py-3 font-semibold">{{ playerName(payment.playerId) }}</td>
                <td>{{ payment.planLabel }}</td><td>{{ dateLabel(payment.dueDate) }}</td>
                <td>{{ payment.amount | number:'1.2-2' }} {{ payment.currency }}</td>
                <td>{{ payment.mode ? modes[payment.mode] : '—' }}</td><td>{{ labels[payment.status] }}</td>
                <td>
                  @if (payment.status === 'PAID') {
                    <button type="button" class="font-semibold text-pitch" [disabled]="busy()" (click)="receipt(payment)">Reçu PDF</button>
                  } @else if (payment.status !== 'CANCELLED') {
                    @if (isAdmin()) {
                      <button type="button" class="mr-3 font-semibold text-pitch" [disabled]="busy()" (click)="openSettlement(payment)">Enregistrer</button>
                      <button type="button" class="mr-3 text-rose-700" [disabled]="busy()" (click)="cancel(payment.id)">Annuler</button>
                    }
                    <button type="button" class="font-semibold text-pitch" [disabled]="busy() || !!checkoutId()" (click)="openCard(payment.id)">Payer par carte</button>
                  }
                </td>
              </tr>
            } @empty {
              <tr><td colspan="7" class="py-5 text-night-900/65">Aucune cotisation à afficher.</td></tr>
            }
          </tbody>
        </table>
      }
    </div>
  `,
})
export class PaymentsComponent {
  private readonly api = inject(PaymentService);
  private readonly auth = inject(AuthService);
  private readonly playerApi = inject(PlayerService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly cardContainer = viewChild.required<ElementRef<HTMLElement>>('cardContainer');
  private card?: PaymentElement;
  private destroyed = false;
  private settlementKey = '';
  private settlementData = '';
  private creationReference = crypto.randomUUID();
  readonly error = signal('');
  readonly notice = signal('');
  readonly loading = signal(false);
  readonly busy = signal(false);
  readonly createOpen = signal(false);
  readonly players = signal<Player[]>([]);
  readonly playerId = signal('');
  readonly rows = signal<PaymentEntry[]>([]);
  readonly summary = signal<PaymentSummary | null>(null);
  readonly filter = signal<PaymentStatus | ''>('');
  readonly settling = signal<PaymentEntry | null>(null);
  readonly checkoutId = signal('');
  readonly sandbox = signal(false);
  readonly cardReady = signal(false);
  readonly statusOptions = Object.keys(STATUSES) as PaymentStatus[];
  readonly labels = STATUSES;
  readonly modes = MODES;
  readonly dateLabel = shortDate;
  readonly isAdmin = computed(() => this.auth.currentUser()?.roles.includes('admin') ?? false);
  readonly filteredRows = computed(() => this.rows().filter((payment) => !this.filter() || this.filter() === payment.status));
  private readonly reload = signal(0);
  private readonly request = computed(() => ({ playerId: this.playerId(), reload: this.reload() }));

  draft = this.emptyDraft();
  settlementMode: ManualPaymentMode = 'CASH';
  settlementReference = '';

  constructor() {
    this.destroyRef.onDestroy(() => { this.destroyed = true; this.card?.destroy(); });
    const players = this.isAdmin() ? this.playerApi.list() : this.playerApi.listAssigned();
    players.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (rows) => {
        this.players.set(rows);
        if (!this.isAdmin()) this.playerId.set(rows[0]?.id ?? '');
      },
      error: (error) => this.error.set(requestError(error, 'Impossible de charger les joueurs.')),
    });

    toObservable(this.request).pipe(
      switchMap(({ playerId }) => {
        this.rows.set([]);
        this.summary.set(null);
        if (!this.isAdmin() && !playerId) return of(null);
        this.loading.set(true);
        return this.api.list(playerId).pipe(
          catchError((error) => { this.error.set(requestError(error, 'Impossible de charger les cotisations.')); return of(null); }),
          finalize(() => this.loading.set(false)),
        );
      }),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((data) => {
      if (data) { this.rows.set(data.rows); this.summary.set(data.summary); }
    });
  }

  playerName(id: string): string {
    const player = this.players().find((item) => item.id === id);
    return player ? `${player.firstName} ${player.lastName}` : `Joueur ${id.slice(0, 8)}`;
  }

  private emptyDraft() {
    return { playerId: '', planLabel: '', amount: null as number | null, dueDate: localDate(), email: '' };
  }

  changePlayer(id: string): void {
    this.error.set('');
    this.notice.set('');
    this.closeCard();
    this.settling.set(null);
    this.playerId.set(id);
  }

  refresh(): void { this.error.set(''); this.reload.update((version) => version + 1); }

  create(): void {
    const { playerId, planLabel, amount, dueDate, email } = this.draft;
    if (!playerId || !planLabel.trim() || amount === null || !(amount > 0)) return;
    this.commit(this.api.create({
      playerId, planLabel: planLabel.trim(), amount, dueDate, clientReference: this.creationReference, recipientEmail: email.trim() || null,
    }), () => {
      this.draft = this.emptyDraft();
      this.creationReference = crypto.randomUUID();
      this.createOpen.set(false);
      this.refresh();
    });
  }

  openSettlement(payment: PaymentEntry): void {
    this.settlementMode = 'CASH';
    this.settlementReference = '';
    this.settlementKey = '';
    this.settlementData = '';
    this.settling.set(payment);
  }

  settle(payment: PaymentEntry): void {
    const reference = this.settlementReference.trim();
    if (!reference) return;
    const data = `${this.settlementMode}:${reference}`;
    if (data !== this.settlementData) {
      this.settlementData = data;
      this.settlementKey = crypto.randomUUID();
    }
    this.commit(this.api.settle(payment, this.settlementMode, reference, this.settlementKey), () => {
      this.settling.set(null);
      this.refresh();
    });
  }

  export(): void { this.commit(this.api.export(this.playerId()), (blob) => downloadFile(blob, 'cotisations.xlsx')); }
  receipt(payment: PaymentEntry): void {
    this.commit(this.api.receipt(payment.id), (blob) => downloadFile(blob, `recu-${payment.id}.pdf`));
  }

  cancel(id: string): void {
    if (window.confirm('Annuler cette cotisation ?')) this.commit(this.api.cancel(id), () => this.refresh());
  }

  openCard(id: string): void {
    this.error.set('');
    this.notice.set('');
    this.settling.set(null);
    this.checkoutId.set(id);
    this.busy.set(true);
    this.api.checkout(id).pipe(
      switchMap(async (checkout) => {
        const yp = await loadPaymentLibrary();
        if (this.destroyed || this.checkoutId() !== id) return;
        this.sandbox.set(checkout.sandbox);
        this.card = yp(checkout.publicKey, { locale: 'fr' }).elements({
          token: checkout.token, container: this.cardContainer().nativeElement, gateways: ['credit-card'],
        });
        await this.card.mount();
        if (!this.destroyed && this.checkoutId() === id) this.cardReady.set(true);
      }),
      finalize(() => this.busy.set(false)),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe({
      error: (error) => {
        this.closeCard();
        this.error.set(requestError(error, error instanceof Error ? error.message : 'Le paiement par carte est indisponible.'));
      },
    });
  }

  closeCard(): void {
    this.card?.destroy();
    this.card = undefined;
    this.checkoutId.set('');
    this.cardReady.set(false);
    this.sandbox.set(false);
  }

  async confirmCard(): Promise<void> {
    if (!this.card || !this.cardReady() || this.busy()) return;
    this.error.set('');
    this.busy.set(true);
    try {
      const result = await this.card.confirm();
      if (this.destroyed) return;
      if (result.status === 'succeeded') {
        const sandbox = this.sandbox();
        this.closeCard();
        this.refresh();
        this.notice.set(sandbox
          ? 'Transaction de test terminée. La cotisation reste ouverte.'
          : 'Le paiement a été transmis. Actualisez la liste pour vérifier sa confirmation.');
      } else {
        this.error.set(result.error?.message ?? 'Le paiement a échoué.');
      }
    } catch {
      this.error.set('Le paiement a échoué.');
    } finally {
      this.busy.set(false);
    }
  }

  private commit<T>(request: Observable<T>, onSuccess: (value: T) => void): void {
    this.error.set('');
    this.notice.set('');
    this.busy.set(true);
    request.pipe(finalize(() => this.busy.set(false)), takeUntilDestroyed(this.destroyRef)).subscribe({
      next: onSuccess,
      error: (error) => this.error.set(requestError(error, 'Impossible de terminer cette opération.')),
    });
  }
}
