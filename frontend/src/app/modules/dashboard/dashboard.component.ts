import { DatePipe, DecimalPipe } from '@angular/common';
import { HttpClient, HttpParams } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { toObservable, takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { catchError, firstValueFrom, forkJoin, map, of, switchMap } from 'rxjs';
import { ApiPage } from '../../core/api/api-page';
import { apiErrorMessage } from '../../core/api/api-error';
import { FEATURE_ROLES } from '../../core/app-access';
import { USER_ROLE_LABELS } from '../../core/models/user.model';
import { AuthService } from '../../core/services/auth.service';
import { TeamService } from '../../core/services/team.service';
import { PlayerService } from '../../core/services/player.service';
import { PageHeaderComponent } from '../../shared/ui/page-header/page-header.component';

interface Section<T> {
  status: 'ok' | 'unavailable';
  data: T | null;
}

interface Dashboard {
  players?: number;
  teams?: number;
  coaches?: number;
  teamPlayers?: number;
  attendance?: Section<{ attendanceRatePct: number | null; markedAttendanceCount: number }>;
  finance?: Section<{ currency: string; collected: number; pending: number; overdue: number }>;
  performance?: Section<{ reports?: number; reviewedReports?: number; totalElements?: number }>;
  medical?: Section<{ acute7Days: number }>;
}

interface TrainingPreview {
  id: string;
  title: string;
  location: string;
  startsAt: string;
  status: string;
}

interface MatchPreview {
  id: string;
  homeTeam: string;
  awayTeam: string;
  venue: string;
  startsAt: string;
  status: string;
}

interface LinkedPlayer {
  id: string;
  name: string;
}

@Component({
  selector: 'sfa-dashboard',
  standalone: true,
  imports: [DatePipe, DecimalPipe, FormsModule, RouterLink, PageHeaderComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sfa-page-header [title]="firstName ? 'Bonjour, ' + firstName : 'Tableau de bord'">
      <a routerLink="/parametres" class="btn-secondary">{{ roleLabel }}</a>
    </sfa-page-header>

    @if (teamChoices().length || linkedPlayers().length > 1) {
      <div class="mb-5 flex flex-wrap gap-3">
        @if (teamChoices().length) {
          <label class="grid gap-1 text-sm">Équipe
            <select class="input-field" [ngModel]="selectedTeam()" (ngModelChange)="selectedTeam.set($event)">
              @if (management) { <option value="">Toute l’académie</option> }
              @for (team of teamChoices(); track team.id) {
                <option [value]="team.id">{{ team.name }} · {{ team.season }}</option>
              }
            </select>
          </label>
        }
        @if (linkedPlayers().length > 1) {
          <label class="grid gap-1 text-sm">Joueur
            <select class="input-field" [ngModel]="selectedPlayer()" (ngModelChange)="selectedPlayer.set($event)">
              @for (player of linkedPlayers(); track player.id) { <option [value]="player.id">{{ player.name }}</option> }
            </select>
          </label>
        }
      </div>
    }
    @if (error(); as message) {
      <p role="alert" class="mb-4 text-sm text-red-700">{{ message }}</p>
    }
    @if (dashboard(); as summary) {
      <div class="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
        @if (summary.players !== undefined && !selectedTeam()) {
          <section class="card"><p>Joueurs de l’académie</p><a class="mt-1 block text-3xl font-bold text-pitch" routerLink="/joueurs">{{ summary.players }}</a></section>
          <section class="card"><p>Équipes</p><a class="mt-1 block text-3xl font-bold text-pitch" routerLink="/equipes">{{ summary.teams }}</a></section>
          <section class="card"><p>Coachs</p><p class="mt-1 text-3xl font-bold">{{ summary.coaches }}</p></section>
        }
        @if (summary.teamPlayers !== undefined) {
          <section class="card">
            <p>Joueurs de l’équipe</p>
            @if (canViewPlayers) {
              <a class="mt-1 block text-3xl font-bold text-pitch" routerLink="/joueurs" [queryParams]="{ equipe: selectedTeam() }">{{ summary.teamPlayers }}</a>
            } @else {
              <p class="mt-1 text-3xl font-bold">{{ summary.teamPlayers }}</p>
            }
          </section>
        }
        @if (canViewAttendance && summary.attendance; as section) {
          <section class="card">
            <p>Présence aux séances</p>
            @if (section.data?.attendanceRatePct != null) {
              <p class="mt-1 text-3xl font-bold">{{ section.data?.attendanceRatePct | number:'1.0-1' }} %</p>
            } @else {
              <p class="mt-2 text-sm text-night-900/60">{{ stateLabel(section) }}</p>
            }
          </section>
        }
        @if (summary.finance; as section) {
          <section class="card">
            <div class="flex items-center justify-between gap-2">
              <p>Cotisations en retard</p>
              <a routerLink="/paiements" class="text-sm font-semibold text-pitch">Voir les paiements</a>
            </div>
            @if (section.data; as finance) {
              <p class="mt-1 text-3xl font-bold">{{ finance.overdue | number:'1.2-2' }} {{ finance.currency }}</p>
            } @else {
              <p class="mt-2 text-sm text-night-900/60">{{ stateLabel(section) }}</p>
            }
          </section>
        }
        @if (canViewVideo && summary.performance; as section) {
          <section class="card">
            <div class="flex items-center justify-between gap-2">
              <p>Rapports vidéo</p>
              <a routerLink="/analyse-video" class="text-sm font-semibold text-pitch">Voir les rapports</a>
            </div>
            @if (section.data; as performance) {
              <p class="mt-1 text-3xl font-bold">{{ performance.reports ?? performance.totalElements ?? 0 }}</p>
              @if (performance.reviewedReports !== undefined) {
                <p class="text-sm text-night-900/60">{{ performance.reviewedReports }} relus</p>
              }
            } @else {
              <p class="mt-2 text-sm text-night-900/60">{{ stateLabel(section) }}</p>
            }
          </section>
        }
      </div>
    } @else if (loading()) {
      <p class="text-sm text-night-900/60">Chargement des données…</p>
    } @else if (!error() && supported) {
      <p class="text-sm text-night-900/60">{{ family ? 'Aucun joueur lié à ce compte.' : 'Aucune équipe n’est attribuée à ce compte.' }}</p>
    }
    @if (canViewMedical && (dashboard()?.medical || canViewPlayers || !dashboard())) {
      <p class="mt-5"><a routerLink="/suivi-medical" class="text-sm font-semibold text-pitch">Accéder au suivi médical</a></p>
    }

    @if (selectedTeam() && !loading()) {
      <div class="mt-5 grid gap-4 lg:grid-cols-2">
        <section class="card">
          <div class="flex items-center justify-between gap-2">
            <h2 class="text-lg font-semibold">Prochaines séances</h2>
            <a routerLink="/entrainements" class="text-sm font-semibold text-pitch">Voir le calendrier</a>
          </div>
          @if (trainings(); as sessions) {
            <ul class="mt-2 divide-y divide-night-900/10">
              @for (session of sessions; track session.id) {
                <li class="py-3">
                  <p class="font-semibold">{{ session.title }}</p>
                  <p class="text-sm text-night-900/60">{{ session.startsAt | date:'dd/MM/yyyy HH:mm' }} · {{ session.location }}</p>
                </li>
              } @empty { <li class="py-3 text-sm text-night-900/60">Aucune séance à venir.</li> }
            </ul>
          } @else { <p class="mt-2 text-sm text-night-900/60">Séances indisponibles.</p> }
        </section>
        <section class="card">
          <div class="flex items-center justify-between gap-2">
            <h2 class="text-lg font-semibold">Prochain match</h2>
            <a routerLink="/matchs" class="text-sm font-semibold text-pitch">Voir les matchs</a>
          </div>
          @if (matches(); as fixtures) {
            @if (fixtures[0]; as match) {
              <p class="mt-3 font-semibold">{{ match.homeTeam }} – {{ match.awayTeam }}</p>
              <p class="mt-1 text-sm text-night-900/60">{{ match.startsAt | date:'dd/MM/yyyy HH:mm' }} · {{ match.venue }}</p>
            } @else { <p class="mt-2 text-sm text-night-900/60">Aucun match à venir.</p> }
          } @else { <p class="mt-2 text-sm text-night-900/60">Matchs indisponibles.</p> }
        </section>
      </div>
    }
  `,
})
export class DashboardComponent {
  private readonly auth = inject(AuthService);
  private readonly teams = inject(TeamService);
  private readonly players = inject(PlayerService);
  private readonly http = inject(HttpClient);
  private readonly user = this.auth.currentUser();
  readonly firstName = this.user?.firstName ?? '';
  readonly roleLabel = this.user?.role ? USER_ROLE_LABELS[this.user.role] : 'Mon compte';
  readonly management = this.auth.hasAnyRole('admin', 'technical_director');
  readonly family = this.auth.hasAnyRole('parent', 'player')
    && !this.auth.hasAnyRole('admin', 'technical_director', 'coach', 'medical', 'analyst');
  readonly supported = this.management || this.family || this.auth.hasAnyRole('coach', 'medical', 'analyst');
  readonly canViewPlayers = this.auth.hasAnyRole(...FEATURE_ROLES.players);
  readonly canViewVideo = this.auth.hasAnyRole(...FEATURE_ROLES.video);
  readonly canViewMedical = this.auth.hasAnyRole(...FEATURE_ROLES.medical);
  readonly canViewAttendance = this.auth.hasAnyRole('admin', 'technical_director', 'coach', 'medical');
  readonly teamChoices = this.teams.teams;
  readonly selectedTeam = signal('');
  readonly selectedPlayer = signal(this.family ? this.user?.playerIds[0] ?? '' : '');
  readonly linkedPlayers = signal<LinkedPlayer[]>([]);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly dashboard = signal<Dashboard | null>(null);
  readonly trainings = signal<TrainingPreview[] | null>(null);
  readonly matches = signal<MatchPreview[] | null>(null);
  private readonly selections = computed(() => ({ team: this.selectedTeam(), player: this.selectedPlayer() }));
  private readonly initialized = signal(false);

  constructor() {
    const selection = computed(() => this.initialized() ? this.selections() : null);
    toObservable(selection).pipe(
      switchMap((filters) => {
        if (!filters) return of(null);
        const { team, player } = filters;
        if (!this.supported || (this.family && !player) || (!this.management && !this.family && !team && !this.auth.hasAnyRole('medical'))) {
          return of(null);
        }
        this.loading.set(true);
        this.dashboard.set(null);
        this.error.set('');
        let params = new HttpParams();
        if (team) params = params.set('teamId', team);
        if (player) params = params.set('playerId', player);

        const from = new Date();
        const until = new Date(from.getTime() + 60 * 86400000);
        const window = { teamId: team, from: from.toISOString(), until: until.toISOString(), size: 10 };
        return forkJoin({
          dashboard: this.http.get<Dashboard>('/api/v1/dashboard', { params }).pipe(catchError((error) => {
            this.error.set(apiErrorMessage(error, 'Impossible de charger le tableau de bord.'));
            return of(null);
          })),
          trainings: team ? this.http.get<ApiPage<TrainingPreview>>('/api/v1/trainings', { params: window }).pipe(
            map((page) => page.content.filter((session) => !['CANCELLED', 'COMPLETED'].includes(session.status)).slice(0, 3)),
            catchError(() => of(null)),
          ) : of(null),
          matches: team ? this.http.get<ApiPage<MatchPreview>>('/api/v1/matches', { params: window }).pipe(
            map((page) => page.content.filter((match) => !['CANCELLED', 'COMPLETED', 'PLAYED'].includes(match.status))),
            catchError(() => of(null)),
          ) : of(null),
        });
      }),
      takeUntilDestroyed(),
    ).subscribe((view) => {
      if (!this.initialized()) return;
      this.dashboard.set(view?.dashboard ?? null);
      this.trainings.set(view?.trainings ?? null);
      this.matches.set(view?.matches ?? null);
      this.loading.set(false);
    });
    void this.initialize();
  }

  private async initialize(): Promise<void> {
    try {
      const teams = await firstValueFrom(this.teams.list());
      if (!this.management) this.selectedTeam.set(teams[0]?.id ?? '');
    } catch (error) {
      this.error.set(apiErrorMessage(error, 'Impossible de charger les équipes.'));
    } finally {
      this.initialized.set(true);
    }
    const linked = this.family ? this.user?.playerIds ?? [] : [];
    if (linked.length > 1) {
      try {
        const players = await firstValueFrom(this.players.list());
        this.linkedPlayers.set(players.filter((player) => linked.includes(player.id))
          .map((player) => ({ id: player.id, name: `${player.firstName} ${player.lastName}` })));
      } catch (error) {
        this.error.set(apiErrorMessage(error, 'Impossible de charger les joueurs liés.'));
      }
    }
  }

  stateLabel(section: Section<unknown>): string {
    return section.status === 'unavailable' ? 'Données indisponibles.' : 'Aucune donnée enregistrée.';
  }
}
