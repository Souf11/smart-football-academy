import { Component, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { IonContent, IonHeader, IonIcon, IonSearchbar, IonTitle, IonToolbar } from '@ionic/angular/standalone';
import { PlayerService } from '../../core/services/player.service';
import { DOSSIER_LABELS, DossierStatus, Player } from '../../core/models/player.model';
import { AvatarComponent } from '../../shared/ui/avatar/avatar.component';
import { RequestState } from '../../core/api/request-state';
import { RequestStatusComponent } from '../../shared/ui/request-status/request-status.component';

const PAGE_SIZE = 7;

const DOSSIER_TONE: Record<DossierStatus, string> = {
  complet: 'bg-pitch-50 text-pitch-700',
  documents_manquants: 'bg-amber-50 text-amber-700',
  consentement_attente: 'bg-amber-50 text-amber-700',
};

@Component({
  selector: 'sfa-players',
  standalone: true,
  imports: [CommonModule, IonHeader, IonToolbar, IonTitle, IonContent, IonIcon, IonSearchbar, AvatarComponent, RequestStatusComponent],
  template: `
    <ion-header class="ion-no-border">
      <ion-toolbar color="light">
        <ion-title class="font-display text-xl font-bold uppercase">Joueurs</ion-title>
      </ion-toolbar>
      <ion-toolbar color="light">
        <ion-searchbar
          placeholder="Rechercher un joueur"
          [debounce]="150"
          (ionInput)="onQueryChange($event)"
          class="px-2 pb-1"
        ></ion-searchbar>
      </ion-toolbar>
    </ion-header>

    <ion-content [fullscreen]="true">
      <div class="flex gap-2 overflow-x-auto px-4 pb-3 pt-3">
        @for (cat of categories(); track cat) {
          <button
            type="button"
            (click)="setCategory(cat)"
            class="shrink-0 rounded-full border px-4 py-1.5 text-sm font-semibold transition"
            [class]="category() === cat ? 'border-night-900 bg-night-900 text-white' : 'border-night-900/12 text-night-900/60'"
          >
            {{ cat }}
          </button>
        }
      </div>

      <div class="flex flex-col divide-y divide-night-900/6 px-4">
        <sfa-request-status [loading]="players.loading()" [error]="players.error()" (retry)="ionViewWillEnter()" />
        @for (player of pagedPlayers(); track player.id) {
          <div class="flex items-center gap-3 py-3.5">
            <sfa-avatar [initials]="player.initials" [size]="40" />
            <div class="min-w-0 flex-1">
              <p class="truncate font-semibold text-night-900">{{ player.firstName }} {{ player.lastName }}</p>
              <p class="text-xs text-night-900/45">{{ player.category }} · n° {{ player.jerseyNumber }} · {{ player.position }}</p>
            </div>
            <span class="shrink-0 whitespace-nowrap rounded-full px-2.5 py-1 text-[11px] font-semibold" [class]="dossierTone[player.dossierStatus]">
              {{ dossierLabels[player.dossierStatus] }}
            </span>
          </div>
        } @empty {
          @if (players.value()) {
            <p class="py-10 text-center text-sm text-night-900/65">Aucun joueur ne correspond à cette recherche.</p>
          }
        }
      </div>

      @if (filteredPlayers().length > 0) {
        <div class="flex items-center justify-between px-4 py-5 text-sm text-night-900/55">
          <p>{{ rangeLabel() }}</p>
          <div class="flex gap-2">
            <button type="button" class="btn-secondary px-3.5 py-2" [disabled]="page() === 1" (click)="page.set(page() - 1)">
              <ion-icon name="chevron-back-outline" class="text-sm" />
            </button>
            <button type="button" class="btn-secondary px-3.5 py-2" [disabled]="page() === totalPages()" (click)="page.set(page() + 1)">
              <ion-icon name="chevron-forward-outline" class="text-sm" />
            </button>
          </div>
        </div>
      }
    </ion-content>
  `,
})
export class PlayersPage {
  private readonly playerService = inject(PlayerService);

  readonly players = new RequestState<Player[]>();
  readonly categories = computed(() => ['Toutes', ...new Set((this.players.value() ?? []).map((player) => player.category))]);
  readonly dossierLabels = DOSSIER_LABELS;
  readonly dossierTone = DOSSIER_TONE;

  readonly category = signal('Toutes');
  readonly query = signal('');
  readonly page = signal(1);

  readonly filteredPlayers = computed(() => {
    const category = this.category();
    const query = this.query().trim().toLowerCase();

    return (this.players.value() ?? []).filter((p) => {
      const matchesCategory = category === 'Toutes' || p.category === category;
      const matchesQuery = !query || `${p.firstName} ${p.lastName}`.toLowerCase().includes(query);
      return matchesCategory && matchesQuery;
    });
  });

  ionViewWillEnter(): void {
    this.category.set('Toutes');
    this.page.set(1);
    this.players.load(this.playerService.list());
  }

  readonly totalPages = computed(() => Math.max(1, Math.ceil(this.filteredPlayers().length / PAGE_SIZE)));

  readonly pagedPlayers = computed(() => {
    const start = (this.page() - 1) * PAGE_SIZE;
    return this.filteredPlayers().slice(start, start + PAGE_SIZE);
  });

  readonly rangeLabel = computed(() => {
    const total = this.filteredPlayers().length;
    const start = (this.page() - 1) * PAGE_SIZE + 1;
    const end = Math.min(total, this.page() * PAGE_SIZE);
    return `${start} à ${end} sur ${total} joueurs`;
  });

  setCategory(category: string): void {
    this.category.set(category);
    this.page.set(1);
  }

  onQueryChange(event: Event): void {
    const value = (event as CustomEvent).detail?.value ?? '';
    this.query.set(value);
    this.page.set(1);
  }
}
