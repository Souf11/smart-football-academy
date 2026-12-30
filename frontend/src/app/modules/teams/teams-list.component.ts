import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { apiErrorMessage } from '../../core/api/api-error';
import { Branch, Coach, Team, TeamInput } from '../../core/models/team.model';
import { AuthService } from '../../core/services/auth.service';
import { PlayerService } from '../../core/services/player.service';
import { TeamService } from '../../core/services/team.service';
import { NoticeComponent } from '../../shared/ui/notice/notice.component';
import { LoadingComponent } from '../../shared/ui/loading/loading.component';
import { StatusPillComponent } from '../../shared/ui/status-pill/status-pill.component';
import { PageHeaderComponent } from '../../shared/ui/page-header/page-header.component';
import { IconComponent } from '../../shared/ui/icon/icon.component';

@Component({
  selector: 'sfa-teams-list',
  standalone: true,
  imports: [FormsModule, RouterLink, PageHeaderComponent, IconComponent, NoticeComponent, LoadingComponent, StatusPillComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sfa-page-header title="Équipes">
      @if (seasons().length > 1) {
        <select aria-label="Saison" class="input-field !w-auto" [ngModel]="season()" (ngModelChange)="season.set($event)">
          <option value="">Toutes les saisons</option>
          @for (value of seasons(); track value) { <option [value]="value">{{ value }}</option> }
        </select>
      }
      @if (canManage) {
        <button type="button" class="btn-primary" (click)="open()">
          <sfa-icon name="plus" [size]="16" /> Nouvelle équipe
        </button>
      }
    </sfa-page-header>

    <sfa-notice [message]="error()" />
    @if (editing()) {
      <section class="card mb-5">
        <div class="flex flex-wrap items-center justify-between gap-2">
          <h2 class="section-title">{{ editingId ? 'Modifier l’équipe' : 'Nouvelle équipe' }}</h2>
          <button type="button" class="btn-ghost btn-icon -mr-2" aria-label="Fermer" title="Fermer" (click)="editing.set(false)"><sfa-icon name="x" [size]="18" /></button>
        </div>
        @if (referencesLoading()) {
          <p class="mt-4 text-sm text-night-900/70">Chargement des sites…</p>
        } @else {
          @if (branchOpen()) {
            <form class="mt-4 grid gap-4 sm:grid-cols-2" #branchForm="ngForm" (ngSubmit)="addBranch()">
              <h3 class="font-semibold sm:col-span-2">Nouveau site</h3>
              <label class="field">Nom
                <input name="branchName" class="input-field" [(ngModel)]="branchDraft.name" maxlength="120" required />
              </label>
              <label class="field">Ville
                <input name="city" class="input-field" [(ngModel)]="branchDraft.city" maxlength="120" required />
              </label>
              <label class="field sm:col-span-2">Adresse
                <input name="address" class="input-field" [(ngModel)]="branchDraft.address" maxlength="500" required />
              </label>
              <div class="flex flex-wrap gap-2 sm:col-span-2">
                <button type="submit" class="btn-primary" [disabled]="branchForm.invalid || saving()">Créer le site</button>
                @if (branches().length) {
                  <button type="button" class="btn-secondary" (click)="branchOpen.set(false)">Annuler</button>
                }
              </div>
            </form>
          } @else {
            <form class="mt-4 grid gap-4 sm:grid-cols-2" #teamForm="ngForm" (ngSubmit)="save()">
              <label class="field">Nom de l’équipe
                <input name="name" class="input-field" [(ngModel)]="draft.name" maxlength="120" required />
              </label>
              <label class="field">Catégorie
                <input name="category" class="input-field" [(ngModel)]="draft.category" pattern="U[0-9]{1,2}|SENIOR" placeholder="U15" required />
              </label>
              <label class="field">Saison
                <input name="season" class="input-field" [(ngModel)]="draft.season" pattern="[0-9]{4}-[0-9]{4}" placeholder="2026-2027" required />
              </label>
              <label class="field">Site
                <select class="input-field" name="branch" [ngModel]="draft.branchId" (ngModelChange)="assignBranch($event)" required>
                  <option value="">Choisir un site</option>
                  @for (branch of branches(); track branch.id) {
                    <option [value]="branch.id">{{ branch.name }} · {{ branch.city }}</option>
                  }
                </select>
              </label>
              <label class="field">Coach
                <select class="input-field" name="coach" [(ngModel)]="draft.coachId">
                  <option [ngValue]="null">Sans coach</option>
                  @for (coach of branchCoaches(); track coach.id) {
                    <option [ngValue]="coach.id">{{ coach.firstName }} {{ coach.lastName }}</option>
                  }
                </select>
              </label>
              <div class="flex flex-wrap gap-2 sm:col-span-2">
                <button type="submit" class="btn-primary" [disabled]="teamForm.invalid || saving()">Enregistrer</button>
                <button type="button" class="btn-secondary" (click)="branchOpen.set(true)">Ajouter un site</button>
              </div>
            </form>
          }
        }
      </section>
    }

    <section class="panel">
      @if (loading()) { <div class="p-5"><sfa-loading label="Chargement des équipes…" /></div> }
      @else if (!filteredTeams().length) { <p class="empty">Aucune équipe à afficher.</p> }
      @else {
        <table class="data-table">
          <thead>
            <tr>
              <th>Équipe</th><th class="hidden sm:table-cell">Saison</th><th class="hidden md:table-cell">Coach</th>
              @if (playerCounts()) { <th class="hidden text-right sm:table-cell">Joueurs</th> }
              <th><span class="sr-only">Actions</span></th>
            </tr>
          </thead>
          <tbody>
            @for (team of filteredTeams(); track team.id) {
              <tr>
                <td>
                  <span class="flex flex-wrap items-center gap-2">
                    <span class="font-semibold">{{ team.name }}</span>
                    @if (team.isOwn) { <sfa-status-pill label="Mon équipe" tone="success" /> }
                  </span>
                  <span class="text-xs text-night-900/70">{{ team.category }}<span class="sm:hidden">, {{ team.season }}</span></span>
                </td>
                <td class="hidden tabular-nums sm:table-cell">{{ team.season }}</td>
                <td class="hidden md:table-cell" [class.opacity-70]="!coachName(team.coachId)">{{ coachName(team.coachId) || (team.coachId ? '—' : 'Sans coach') }}</td>
                @if (playerCounts(); as counts) { <td class="hidden text-right tabular-nums sm:table-cell">{{ counts.get(team.id) ?? 0 }}</td> }
                <td>
                  <span class="flex flex-wrap justify-end gap-x-5 gap-y-2">
                    @if (canReadPlayers) {
                      <a routerLink="/joueurs" [queryParams]="{ equipe: team.id }" class="btn-link">Voir l’effectif</a>
                    }
                    @if (canManage) {
                      <button type="button" class="btn-link" [attr.aria-label]="'Modifier ' + team.name" (click)="open(team)">Modifier</button>
                    }
                  </span>
                </td>
              </tr>
            }
          </tbody>
        </table>
      }
    </section>
  `,
})
export class TeamsListComponent {
  private readonly auth = inject(AuthService);
  private readonly teamService = inject(TeamService);
  private readonly players = inject(PlayerService);
  readonly canManage = this.auth.hasAnyRole('admin');
  readonly canReadPlayers = this.auth.hasAnyRole('admin', 'technical_director', 'coach', 'medical', 'parent', 'player');
  readonly loading = signal(true);
  readonly referencesLoading = signal(false);
  readonly saving = signal(false);
  readonly error = signal('');
  readonly editing = signal(false);
  readonly branchOpen = signal(false);
  readonly branches = signal<Branch[]>([]);
  readonly coaches = signal<Coach[]>([]);
  readonly playerCounts = signal<Map<string, number> | null>(null);
  readonly season = signal('');
  readonly seasons = computed(() => Array.from(new Set(this.teamService.teams().map((team) => team.season))).sort().reverse());
  readonly filteredTeams = computed(() => this.teamService.teams().filter((team) => !this.season() || team.season === this.season()));
  editingId?: string;
  draft: TeamInput = { branchId: '', coachId: null, name: '', category: '', season: '' };
  branchDraft = { name: '', city: '', address: '' };

  constructor() {
    void this.loadTeams();
    void this.loadCoaches();
    if (this.auth.hasAnyRole('admin', 'technical_director', 'coach', 'medical')) {
      void this.loadCounts();
    }
  }

  private async loadTeams(): Promise<void> {
    try {
      await firstValueFrom(this.teamService.list());
    } catch (error) {
      this.error.set(apiErrorMessage(error, 'Impossible de charger les équipes.'));
    } finally {
      this.loading.set(false);
    }
  }

  private async loadCoaches(): Promise<void> {
    try {
      this.coaches.set(await firstValueFrom(this.teamService.coaches()));
    } catch {
      this.coaches.set([]);
    }
  }

  private async loadCounts(): Promise<void> {
    try {
      const players = await firstValueFrom(this.players.list());
      const counts = new Map<string, number>();
      for (const player of players) {
        for (const id of player.teamIds) counts.set(id, (counts.get(id) ?? 0) + 1);
      }
      this.playerCounts.set(counts);
    } catch {
      this.playerCounts.set(null);
    }
  }

  branchCoaches(): Coach[] {
    return this.coaches().filter((coach) => coach.branchId === this.draft.branchId);
  }

  coachName(id: string | null): string {
    const coach = this.coaches().find((item) => item.id === id);
    return coach ? `${coach.firstName} ${coach.lastName}` : '';
  }

  assignBranch(id: string): void {
    this.draft.branchId = id;
    this.draft.coachId = null;
  }

  async open(team?: Team): Promise<void> {
    this.editingId = team?.id;
    this.draft = team
      ? { branchId: team.branchId, coachId: team.coachId, name: team.name, category: team.category, season: team.season, version: team.version }
      : { branchId: '', coachId: null, name: '', category: '', season: this.season() };
    this.branchOpen.set(false);
    this.editing.set(true);
    this.error.set('');
    this.referencesLoading.set(true);
    try {
      const branches = await firstValueFrom(this.teamService.branches());
      this.branches.set(branches);
      if (!this.draft.branchId && branches.length === 1) this.assignBranch(branches[0].id);
      this.branchOpen.set(!branches.length);
    } catch (error) {
      this.error.set(apiErrorMessage(error, 'Impossible de charger les sites.'));
    } finally {
      this.referencesLoading.set(false);
    }
  }

  async addBranch(): Promise<void> {
    this.saving.set(true);
    this.error.set('');
    try {
      const branch = await firstValueFrom(this.teamService.addBranch(this.branchDraft));
      this.branches.update((items) => [...items, branch]);
      this.assignBranch(branch.id);
      this.branchDraft = { name: '', city: '', address: '' };
      this.branchOpen.set(false);
    } catch (error) {
      this.error.set(apiErrorMessage(error, 'Impossible de créer le site.'));
    } finally {
      this.saving.set(false);
    }
  }

  async save(): Promise<void> {
    this.saving.set(true);
    this.error.set('');
    try {
      const team = await firstValueFrom(this.teamService.save(this.draft, this.editingId));
      if (this.season() && this.season() !== team.season) this.season.set(team.season);
      this.editing.set(false);
      await this.loadTeams();
    } catch (error) {
      this.error.set(apiErrorMessage(error, 'Impossible d’enregistrer l’équipe.'));
    } finally {
      this.saving.set(false);
    }
  }
}
