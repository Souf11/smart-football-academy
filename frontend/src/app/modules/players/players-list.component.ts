import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { PlayerService } from '../../core/services/player.service';
import { DOSSIER_LABELS, DossierStatus } from '../../core/models/player.model';
import { IconComponent } from '../../shared/ui/icon/icon.component';
import { AvatarComponent } from '../../shared/ui/avatar/avatar.component';
import { PageHeaderComponent } from '../../shared/ui/page-header/page-header.component';
import { StatusPillComponent, PillTone } from '../../shared/ui/status-pill/status-pill.component';

const CATEGORIES = ['Toutes', 'U9', 'U11', 'U13', 'U15', 'U17', 'U19'];
const POSITIONS = ['Tous les postes', 'Gardien', 'Défenseur', 'Milieu', 'Attaquant'];
const PAGE_SIZE = 7;

const DOSSIER_TONE: Record<DossierStatus, PillTone> = {
  complet: 'success',
  documents_manquants: 'warning',
  consentement_attente: 'warning',
};

const DOSSIER_ICON: Record<DossierStatus, string> = {
  complet: 'check',
  documents_manquants: 'alert-circle',
  consentement_attente: 'alert-circle',
};

@Component({
  selector: 'sfa-players-list',
  standalone: true,
  imports: [CommonModule, FormsModule, IconComponent, AvatarComponent, PageHeaderComponent, StatusPillComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sfa-page-header eyebrow="Saison 2026/27" title="Joueurs">
      <button type="button" class="btn-secondary">
        <sfa-icon name="download" [size]="16" />
        Exporter
      </button>
      <button type="button" class="btn-primary">
        <sfa-icon name="plus" [size]="16" />
        Ajouter un joueur
      </button>
    </sfa-page-header>

    <div class="card">
      <div class="flex flex-col gap-3 sm:flex-row">
        <div class="relative flex-1">
          <sfa-icon name="search" [size]="17" class="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-night-900/35" />
          <input
            type="text"
            placeholder="Rechercher un joueur"
            class="input-field pl-10"
            [ngModel]="query()"
            (ngModelChange)="onQueryChange($event)"
          />
        </div>
        <div class="relative sm:w-56">
          <select
            class="input-field appearance-none pr-9"
            [ngModel]="position()"
            (ngModelChange)="position.set($event)"
          >
            @for (pos of positions; track pos) {
              <option [value]="pos">{{ pos }}</option>
            }
          </select>
          <sfa-icon name="chevron-down" [size]="15" class="pointer-events-none absolute right-3.5 top-1/2 -translate-y-1/2 text-night-900/40" />
        </div>
      </div>

      <div class="mt-4 flex flex-wrap gap-2">
        @for (cat of categories; track cat) {
          <button
            type="button"
            (click)="setCategory(cat)"
            class="rounded-full border px-4 py-1.5 text-sm font-semibold transition"
            [class]="category() === cat ? 'border-night-900 bg-night-900 text-white' : 'border-night-900/12 text-night-900/60 hover:border-night-900/30'"
          >
            {{ cat }}
          </button>
        }
      </div>

      <div class="mt-5 overflow-x-auto">
        <table class="w-full min-w-[720px] border-collapse text-sm">
          <thead>
            <tr class="text-left text-xs font-semibold uppercase tracking-wide text-night-900/45">
              <th class="pb-3">Joueur</th>
              <th class="pb-3">Poste</th>
              <th class="pb-3">Pied fort</th>
              <th class="pb-3">Présence</th>
              <th class="pb-3">Dossier</th>
              <th class="pb-3"></th>
            </tr>
          </thead>
          <tbody class="divide-y divide-night-900/6">
            @for (player of pagedPlayers(); track player.id) {
              <tr>
                <td class="py-3.5">
                  <div class="flex items-center gap-3">
                    <sfa-avatar [initials]="player.initials" [size]="36" />
                    <div>
                      <p class="font-semibold text-night-900">{{ player.firstName }} {{ player.lastName }}</p>
                      <p class="text-xs text-night-900/45">{{ player.category }} · n° {{ player.jerseyNumber }}</p>
                    </div>
                  </div>
                </td>
                <td class="text-night-900/80">{{ player.position }}</td>
                <td class="text-night-900/80">{{ player.foot }}</td>
                <td class="w-40">
                  <div class="flex items-center gap-2">
                    <div class="h-1.5 w-24 overflow-hidden rounded-full bg-night-900/8">
                      <div class="h-full rounded-full bg-pitch" [style.width.%]="player.attendanceRate"></div>
                    </div>
                    <span class="text-night-900/70">{{ player.attendanceRate }} %</span>
                  </div>
                </td>
                <td>
                  <sfa-status-pill
                    [label]="dossierLabels[player.dossierStatus]"
                    [tone]="dossierTone[player.dossierStatus]"
                    [icon]="dossierIcon[player.dossierStatus]"
                  />
                </td>
                <td class="text-right">
                  <a href="javascript:void(0)" class="font-semibold text-pitch">Fiche</a>
                </td>
              </tr>
            } @empty {
              <tr>
                <td colspan="6" class="py-10 text-center text-night-900/40">Aucun joueur ne correspond à cette recherche.</td>
              </tr>
            }
          </tbody>
        </table>
      </div>

      @if (filteredPlayers().length > 0) {
        <div class="mt-5 flex items-center justify-between text-sm text-night-900/55">
          <p>{{ rangeLabel() }}</p>
          <div class="flex gap-2">
            <button type="button" class="btn-secondary px-4 py-2" [disabled]="page() === 1" (click)="page.set(page() - 1)">
              Précédent
            </button>
            <button type="button" class="btn-secondary px-4 py-2" [disabled]="page() === totalPages()" (click)="page.set(page() + 1)">
              Suivant
            </button>
          </div>
        </div>
      }
    </div>
  `,
})
export class PlayersListComponent {
  private readonly playerService = inject(PlayerService);

  readonly categories = CATEGORIES;
  readonly positions = POSITIONS;
  readonly dossierLabels = DOSSIER_LABELS;
  readonly dossierTone = DOSSIER_TONE;
  readonly dossierIcon = DOSSIER_ICON;

  readonly category = signal('U15');
  readonly position = signal('Tous les postes');
  readonly query = signal('');
  readonly page = signal(1);

  readonly filteredPlayers = computed(() => {
    const category = this.category();
    const position = this.position();
    const query = this.query().trim().toLowerCase();

    return this.playerService.players().filter((p) => {
      const matchesCategory = category === 'Toutes' || p.category === category;
      const matchesPosition = position === 'Tous les postes' || p.position === position;
      const matchesQuery = !query || `${p.firstName} ${p.lastName}`.toLowerCase().includes(query);
      return matchesCategory && matchesPosition && matchesQuery;
    });
  });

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

  onQueryChange(value: string): void {
    this.query.set(value);
    this.page.set(1);
  }
}
