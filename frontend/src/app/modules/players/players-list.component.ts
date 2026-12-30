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
import { NoticeComponent } from '../../shared/ui/notice/notice.component';
import { LoadingComponent } from '../../shared/ui/loading/loading.component';
import { StatusPillComponent } from '../../shared/ui/status-pill/status-pill.component';
import { PageHeaderComponent } from '../../shared/ui/page-header/page-header.component';
import { GuardianInput, PlayerFormComponent } from './player-form.component';

const PAGE_SIZE = 15;

@Component({
  selector: 'sfa-players-list',
  standalone: true,
  imports: [FormsModule, RouterLink, IconComponent, AvatarComponent, PageHeaderComponent, PlayerFormComponent, NoticeComponent, LoadingComponent, StatusPillComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sfa-page-header title="Joueurs">
      @if (canCreate || canPreregister) {
        <button type="button" class="btn-primary" (click)="startCreate()">
          <sfa-icon name="plus" [size]="16" /> {{ canCreate ? 'Ajouter un joueur' : 'Préinscrire un joueur' }}
        </button>
      }
    </sfa-page-header>
    <sfa-notice [message]="error()" />
    @if (draft(); as player) {
      <section class="card mb-5">
        <h2 class="section-title">{{ canCreate ? 'Nouveau joueur' : 'Préinscription' }}</h2>
        <sfa-player-form [draft]="player" [teams]="teamApi.teams()" [guardian]="canCreate ? undefined : guardian"
          [saving]="saving()" (save)="save(player)" (cancel)="draft.set(null)" />
      </section>
    }
    <section class="panel">
      <div class="flex flex-wrap items-end gap-3 border-b p-5">
        <label class="field min-w-48 flex-1">Rechercher
          <input class="input-field" type="search" placeholder="Nom ou prénom" [ngModel]="query()" (ngModelChange)="query.set($event); page.set(1)" />
        </label>
        <label class="field">Catégorie
          <select class="input-field" [ngModel]="category()" (ngModelChange)="category.set($event); page.set(1)">
            <option value="">Toutes</option>
            @for (value of categories(); track value) { <option [value]="value">{{ value }}</option> }
          </select>
        </label>
        <label class="field">Poste
          <select class="input-field" [ngModel]="position()" (ngModelChange)="position.set($event); page.set(1)">
            <option value="">Tous</option>
            @for (value of positions; track value) { <option [value]="value">{{ value }}</option> }
          </select>
        </label>
        @if (selectedTeam(); as id) {
          <span class="flex h-10 items-center gap-1 rounded-lg bg-pitch-100 pl-3 text-sm font-semibold text-pitch-700">
            {{ teamApi.get(id)?.name ?? 'Équipe sélectionnée' }}
            <a routerLink="/joueurs" class="flex h-10 w-9 items-center justify-center rounded-lg hover:bg-pitch/10" aria-label="Effacer le filtre d’équipe" title="Effacer"><sfa-icon name="x" [size]="16" /></a>
          </span>
        }
        @if (filtered().length) {
          <button type="button" class="btn-secondary" (click)="export()">
            <sfa-icon name="download" [size]="16" /> Exporter
          </button>
        }
      </div>
      @if (loading()) { <div class="p-5"><sfa-loading label="Chargement des joueurs…" [rows]="8" /></div> }
      @else if (!rows().length) { <p class="empty">Aucun joueur à afficher.</p> }
      @else {
        <table class="data-table">
          <thead>
            <tr>
              <th>Joueur</th><th class="hidden sm:table-cell">N°</th><th class="hidden md:table-cell">Poste</th>
              <th class="hidden lg:table-cell">Pied fort</th><th>Dossier</th><th class="w-10"><span class="sr-only">Fiche</span></th>
            </tr>
          </thead>
          <tbody>
            @for (player of rows(); track player.id) {
              <tr class="relative">
                <td>
                  <div class="flex items-center gap-3">
                    <sfa-avatar class="hidden sm:block" [initials]="player.initials" [size]="32" />
                    <div class="min-w-0">
                      <a [routerLink]="['/joueurs', player.id]" class="font-semibold after:absolute after:inset-0">{{ player.firstName }} {{ player.lastName }}</a>
                      <p class="text-xs text-night-900/70">{{ player.category }}<span class="md:hidden">, {{ player.position }}</span></p>
                    </div>
                  </div>
                </td>
                <td class="hidden tabular-nums sm:table-cell">{{ player.jerseyNumber }}</td>
                <td class="hidden md:table-cell">{{ player.position }}</td>
                <td class="hidden lg:table-cell">{{ player.foot }}</td>
                <td><sfa-status-pill class="[&_.pill]:whitespace-normal [&_.pill]:rounded-xl" [label]="dossierLabels[player.dossierStatus]" [tone]="player.dossierStatus === 'complet' ? 'success' : 'warning'" /></td>
                <td class="text-night-900/50"><sfa-icon class="flex justify-end" name="chevron-right" [size]="18" /></td>
              </tr>
            }
          </tbody>
        </table>
      }
      @if (pageCount() > 1) {
        <div class="flex flex-wrap items-center justify-between gap-3 border-t px-5 py-3 text-sm">
          <p class="tabular-nums text-night-900/70">Page {{ currentPage() }} sur {{ pageCount() }}, {{ filtered().length }} joueurs</p>
          <div class="flex gap-2">
            <button type="button" class="btn-secondary btn-sm" [disabled]="currentPage() === 1" (click)="page.set(currentPage()-1)">Précédent</button>
            <button type="button" class="btn-secondary btn-sm" [disabled]="currentPage() === pageCount()" (click)="page.set(currentPage()+1)">Suivant</button>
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
