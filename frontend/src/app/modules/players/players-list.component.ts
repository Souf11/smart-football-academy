import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { toSignal } from '@angular/core/rxjs-interop';
import { apiErrorMessage } from '../../core/api/api-error';
import { DOSSIER_LABELS, PLAYER_POSITIONS, Player, PlayerInput } from '../../core/models/player.model';
import { AuthService } from '../../core/services/auth.service';
import { PlayerService } from '../../core/services/player.service';
import { TeamService } from '../../core/services/team.service';
import { IconComponent } from '../../shared/ui/icon/icon.component';
import { AvatarComponent } from '../../shared/ui/avatar/avatar.component';
import { PageHeaderComponent } from '../../shared/ui/page-header/page-header.component';
import { GuardianInput, PlayerFormComponent } from './player-form.component';

const PAGE_SIZE = 15;

@Component({
  selector: 'sfa-players-list',
  standalone: true,
  imports: [FormsModule, RouterLink, IconComponent, AvatarComponent, PageHeaderComponent, PlayerFormComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sfa-page-header title="Joueurs">
      @if (canCreate || canPreregister) {
        <button type="button" class="btn-primary" (click)="startCreate()">
          <sfa-icon name="plus" [size]="16" /> {{ canCreate ? 'Ajouter un joueur' : 'Préinscrire un joueur' }}
        </button>
      }
    </sfa-page-header>
    @if (error(); as message) {
      <p class="mb-4 text-sm text-red-700" role="alert">{{ message }}</p>
    }
    @if (draft(); as player) {
      <section class="card mb-5">
        <h2 class="text-lg font-semibold">{{ canCreate ? 'Nouveau joueur' : 'Préinscription' }}</h2>
        <sfa-player-form [draft]="player" [teams]="teamApi.teams()" [guardian]="canCreate ? undefined : guardian"
          [saving]="saving()" (save)="save(player)" (cancel)="draft.set(null)" />
      </section>
    }
    <section class="card">
      <div class="flex flex-wrap items-end gap-3">
        <label class="min-w-48 flex-1 text-sm">Rechercher
          <input class="input-field mt-1" type="search" placeholder="Nom ou prénom" [ngModel]="query()" (ngModelChange)="query.set($event); page.set(1)" />
        </label>
        <label class="text-sm">Catégorie
          <select class="input-field mt-1" [ngModel]="category()" (ngModelChange)="category.set($event); page.set(1)">
            <option value="">Toutes</option>
            @for (value of categories(); track value) { <option [value]="value">{{ value }}</option> }
          </select>
        </label>
        <label class="text-sm">Poste
          <select class="input-field mt-1" [ngModel]="position()" (ngModelChange)="position.set($event); page.set(1)">
            <option value="">Tous</option>
            @for (value of positions; track value) { <option [value]="value">{{ value }}</option> }
          </select>
        </label>
        @if (selectedTeam(); as id) {
          <label class="text-sm">Équipe
            <div class="mt-1 flex items-center gap-2">
              <span>{{ teamApi.get(id)?.name ?? 'Équipe sélectionnée' }}</span>
              <a routerLink="/joueurs" class="btn-secondary">Effacer</a>
            </div>
          </label>
        }
        @if (filtered().length) {
          <button type="button" class="btn-secondary" (click)="export()">
            <sfa-icon name="download" [size]="16" /> Exporter
          </button>
        }
      </div>
      <div class="mt-5 overflow-x-auto">
        <table class="w-full min-w-[600px] text-left text-sm">
          <thead>
            <tr class="border-b border-night-900/10 text-night-900/60">
              <th class="py-3">Joueur</th><th>Poste</th><th>Pied fort</th><th>Dossier</th><th></th>
            </tr>
          </thead>
          <tbody class="divide-y divide-night-900/10">
            @for (player of rows(); track player.id) {
              <tr>
                <td class="py-3">
                  <div class="flex items-center gap-3">
                    <sfa-avatar [initials]="player.initials" [size]="36" />
                    <div>
                      <p class="font-semibold">{{ player.firstName }} {{ player.lastName }}</p>
                      <p class="text-xs text-night-900/60">{{ player.category }} · n° {{ player.jerseyNumber }}</p>
                    </div>
                  </div>
                </td>
                <td>{{ player.position }}</td>
                <td>{{ player.foot }}</td>
                <td>{{ dossierLabels[player.dossierStatus] }}</td>
                <td class="text-right"><a [routerLink]="['/joueurs', player.id]" class="font-semibold text-pitch">Fiche</a></td>
              </tr>
            } @empty {
              <tr><td colspan="5" class="py-6 text-center text-night-900/60">
                {{ loading() ? 'Chargement des joueurs…' : 'Aucun joueur à afficher.' }}
              </td></tr>
            }
          </tbody>
        </table>
      </div>
      @if (pageCount() > 1) {
        <div class="mt-4 flex flex-wrap items-center justify-between gap-3 text-sm">
          <p>{{ currentPage() }} / {{ pageCount() }} · {{ filtered().length }} joueurs</p>
          <div class="flex gap-2">
            <button type="button" class="btn-secondary" [disabled]="currentPage() === 1" (click)="page.set(currentPage()-1)">Précédent</button>
            <button type="button" class="btn-secondary" [disabled]="currentPage() === pageCount()" (click)="page.set(currentPage()+1)">Suivant</button>
          </div>
        </div>
      }
    </section>
  `,
})
export class PlayersListComponent {
  private readonly auth = inject(AuthService);
  private readonly playerApi = inject(PlayerService);
  private readonly router = inject(Router);
  readonly teamApi = inject(TeamService);
  private readonly params = toSignal(inject(ActivatedRoute).queryParamMap);
  readonly canCreate = this.auth.hasAnyRole('admin');
  readonly canPreregister = this.auth.hasAnyRole('parent');
  readonly selectedTeam = computed(() => this.params()?.get('equipe'));
  readonly players = signal<Player[]>([]);
  readonly loading = signal(true);
  readonly saving = signal(false);
  readonly error = signal('');
  readonly draft = signal<PlayerInput | null>(null);
  readonly guardian: GuardianInput = {
    guardianName: [this.auth.currentUser()?.firstName, this.auth.currentUser()?.lastName].filter(Boolean).join(' '),
    relationship: '',
    phone: this.auth.currentUser()?.phone ?? '',
  };
  readonly dossierLabels = DOSSIER_LABELS;
  readonly positions = PLAYER_POSITIONS;
  readonly category = signal('');
  readonly position = signal('');
  readonly query = signal('');
  readonly page = signal(1);
  readonly categories = computed(() => Array.from(new Set(this.players().map((player) => player.category)))
    .sort((a, b) => a.localeCompare(b, 'fr', { numeric: true })));
  readonly filtered = computed(() => {
    const query = this.query().trim().toLocaleLowerCase('fr');
    const team = this.selectedTeam();
    return this.players().filter((player) => (!team || player.teamIds.includes(team))
      && (!this.category() || player.category === this.category())
      && (!this.position() || player.position === this.position())
      && (!query || `${player.firstName} ${player.lastName}`.toLocaleLowerCase('fr').includes(query)));
  });
  readonly pageCount = computed(() => Math.max(1, Math.ceil(this.filtered().length / PAGE_SIZE)));
  readonly currentPage = computed(() => Math.min(this.page(), this.pageCount()));
  readonly rows = computed(() => {
    const offset = (this.currentPage() - 1) * PAGE_SIZE;
    return this.filtered().slice(offset, offset + PAGE_SIZE);
  });

  constructor() {
    void this.loadPlayers();
    if (this.canCreate || this.selectedTeam()) void this.loadTeams();
  }

  private async loadPlayers(): Promise<void> {
    try {
      this.players.set(await firstValueFrom(this.playerApi.list()));
    } catch (error) {
      this.error.set(apiErrorMessage(error, 'Impossible de charger les joueurs.'));
    } finally {
      this.loading.set(false);
    }
  }

  private async loadTeams(): Promise<void> {
    try {
      await firstValueFrom(this.teamApi.list());
    } catch (error) {
      this.error.set(apiErrorMessage(error, 'Impossible de charger les équipes.'));
    }
  }

  startCreate(): void {
    const team = this.teamApi.get(this.selectedTeam() ?? '');
    this.error.set('');
    this.draft.set({
      firstName: '', lastName: '', birthDate: '', teamId: this.canCreate ? team?.id ?? null : null,
      category: team?.category ?? 'U15', jerseyNumber: 1, position: 'Milieu', foot: 'Droitier',
    });
  }

  async save(input: PlayerInput): Promise<void> {
    this.saving.set(true);
    this.error.set('');
    try {
      const player = await firstValueFrom(this.canCreate ? this.playerApi.create(input) : this.playerApi.preregister(input, this.guardian));
      await this.router.navigate(['/joueurs', player.id]);
    } catch (error) {
      this.error.set(apiErrorMessage(error, 'Impossible d’enregistrer le joueur.'));
    } finally {
      this.saving.set(false);
    }
  }

  export(): void {
    const cell = (value: string | number) => {
      const text = String(value);
      const safe = /^[=+\-@\t\r\n]/.test(text) ? `'${text}` : text;
      return `"${safe.replaceAll('"', '""')}"`;
    };
    const lines = this.filtered().map((player) =>
      [player.firstName, player.lastName, player.category, player.jerseyNumber, player.position, player.foot, DOSSIER_LABELS[player.dossierStatus]]
        .map(cell).join(';'));
    const csv = ['Prénom;Nom;Catégorie;Numéro;Poste;Pied fort;Dossier', ...lines].join('\r\n');
    const url = URL.createObjectURL(new Blob(['\uFEFF', csv], { type: 'text/csv;charset=utf-8' }));
    const download = document.createElement('a');
    download.href = url;
    download.download = 'joueurs.csv';
    download.click();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  }
}
