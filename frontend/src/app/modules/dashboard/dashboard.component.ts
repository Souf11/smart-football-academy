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
import { AuthService } from '../../core/services/auth.service';
import { TeamService } from '../../core/services/team.service';
import { PlayerService } from '../../core/services/player.service';
import { NoticeComponent } from '../../shared/ui/notice/notice.component';
import { LoadingComponent } from '../../shared/ui/loading/loading.component';
import { IconComponent } from '../../shared/ui/icon/icon.component';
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
  imports: [DatePipe, DecimalPipe, FormsModule, RouterLink, PageHeaderComponent, NoticeComponent, LoadingComponent, IconComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sfa-page-header [title]="firstName ? 'Bonjour, ' + firstName : 'Tableau de bord'">
      @if (linkedPlayers().length > 1) {
        <select aria-label="Joueur" class="input-field !w-auto max-w-full" [ngModel]="selectedPlayer()" (ngModelChange)="selectedPlayer.set($event)">
          @for (player of linkedPlayers(); track player.id) { <option [value]="player.id">{{ player.name }}</option> }
        </select>
      }
      @if (teamChoices().length) {
        <select aria-label="Équipe" class="input-field !w-auto max-w-full" [ngModel]="selectedTeam()" (ngModelChange)="selectedTeam.set($event)">
          @if (management) { <option value="">Toute l’académie</option> }
          @for (team of teamChoices(); track team.id) {
            <option [value]="team.id">{{ team.name }} · {{ team.season }}</option>
          }
        </select>
      }
    </sfa-page-header>

    <sfa-notice [message]="error()" />
    @if (dashboard(); as summary) {
      <div class="panel flex flex-wrap gap-px !bg-night-900/10">
        @if (summary.players !== undefined && !selectedTeam()) {
          <a routerLink="/joueurs" class="stat hover:bg-mist"><span class="stat-label">Joueurs de l’académie</span><span class="stat-value">{{ summary.players }}</span></a>
          <a routerLink="/equipes" class="stat hover:bg-mist"><span class="stat-label">Équipes</span><span class="stat-value">{{ summary.teams }}</span></a>
          <div class="stat"><span class="stat-label">Coachs</span><span class="stat-value">{{ summary.coaches }}</span></div>
        }
        @if (summary.teamPlayers !== undefined) {
          @if (canViewPlayers) {
            <a routerLink="/joueurs" [queryParams]="{ equipe: selectedTeam() }" class="stat hover:bg-mist"><span class="stat-label">Joueurs de l’équipe</span><span class="stat-value">{{ summary.teamPlayers }}</span></a>
          } @else {
            <div class="stat"><span class="stat-label">Joueurs de l’équipe</span><span class="stat-value">{{ summary.teamPlayers }}</span></div>
          }
        }
        @if (canViewAttendance && summary.attendance; as section) {
          <div class="stat">
            <span class="stat-label">Présence aux séances</span>
            @if (section.data?.attendanceRatePct != null) {
              <span class="stat-value">{{ section.data?.attendanceRatePct | number:'1.0-1' }} %</span>
            } @else { <span class="muted">{{ stateLabel(section) }}</span> }
          </div>
        }
        @if (canViewVideo && summary.performance; as section) {
          <a routerLink="/analyse-video" class="stat hover:bg-mist">
            <span class="stat-label">Rapports vidéo</span>
            @if (section.data; as performance) {
              <span class="stat-value">{{ performance.reports ?? performance.totalElements ?? 0 }}
                @if (performance.reviewedReports !== undefined) { <span class="font-sans text-sm font-normal text-night-900/70">{{ performance.reviewedReports }} relus</span> }
              </span>
            } @else { <span class="muted">{{ stateLabel(section) }}</span> }
          </a>
        }
      </div>

      @if (summary.finance; as section) {
        <section class="panel mt-5">
          <div class="panel-head">
            <h2 class="section-title">Cotisations</h2>
            <a routerLink="/paiements" class="btn-link">Voir les paiements</a>
          </div>
          <div class="p-5">
            @if (section.data; as finance) {
              <div class="mb-4 flex h-2 gap-0.5 overflow-hidden rounded-full bg-night-900/10" aria-hidden="true">
                <span class="bg-pitch" [style.flexGrow]="finance.collected"></span>
                <span class="bg-amber" [style.flexGrow]="finance.pending"></span>
                <span class="bg-rose-600" [style.flexGrow]="finance.overdue"></span>
              </div>
              <dl class="grid gap-4 sm:grid-cols-3">
                <div><dt class="flex items-center gap-2 text-sm text-night-900/70"><span class="h-2.5 w-2.5 rounded-full bg-pitch"></span>Encaissé</dt><dd class="mt-1 text-lg font-semibold tabular-nums">{{ finance.collected | number:'1.2-2' }} {{ finance.currency }}</dd></div>
                <div><dt class="flex items-center gap-2 text-sm text-night-900/70"><span class="h-2.5 w-2.5 rounded-full bg-amber"></span>En attente</dt><dd class="mt-1 text-lg font-semibold tabular-nums">{{ finance.pending | number:'1.2-2' }} {{ finance.currency }}</dd></div>
                <div><dt class="flex items-center gap-2 text-sm text-night-900/70"><span class="h-2.5 w-2.5 rounded-full bg-rose-600"></span>En retard</dt><dd class="mt-1 text-lg font-semibold tabular-nums">{{ finance.overdue | number:'1.2-2' }} {{ finance.currency }}</dd></div>
              </dl>
            } @else { <p class="muted">{{ stateLabel(section) }}</p> }
          </div>
        </section>
      }
    } @else if (loading()) {
      <div class="card"><sfa-loading label="Chargement des données…" /></div>
    } @else if (!error() && supported) {
      <p class="panel empty">{{ family ? 'Aucun joueur lié à ce compte.' : 'Aucune équipe n’est attribuée à ce compte.' }}</p>
    }

    @if (selectedTeam() && !loading()) {
      <div class="mt-5 grid items-start gap-5 lg:grid-cols-2">
        <section class="panel">
          <div class="panel-head">
            <h2 class="section-title">Prochaines séances</h2>
            <a routerLink="/entrainements" class="btn-link">Voir le calendrier</a>
          </div>
          @if (trainings(); as sessions) {
            <ul class="divide-y">
              @for (session of sessions; track session.id) {
                <li class="flex flex-wrap items-baseline justify-between gap-x-4 px-5 py-3 text-sm">
                  <span class="font-semibold">{{ session.title }}</span>
                  <span class="tabular-nums">{{ session.startsAt | date:'EEE d MMM, HH:mm' }}</span>
                  <span class="w-full text-night-900/70">{{ session.location }}</span>
                </li>
              } @empty { <li class="empty">Aucune séance à venir.</li> }
            </ul>
          } @else { <p class="empty">Séances indisponibles.</p> }
        </section>
        <section class="panel">
          <div class="panel-head">
            <h2 class="section-title">Prochain match</h2>
            <a routerLink="/matchs" class="btn-link">Voir les matchs</a>
          </div>
          @if (matches(); as fixtures) {
            @if (fixtures[0]; as match) {
              <div class="px-5 py-3 text-sm">
                <p class="flex flex-wrap items-baseline justify-between gap-x-4">
                  <span class="font-semibold">{{ match.homeTeam }} – {{ match.awayTeam }}</span>
                  <span class="tabular-nums">{{ match.startsAt | date:'EEE d MMM, HH:mm' }}</span>
                </p>
                <p class="text-night-900/70">{{ match.venue }}</p>
              </div>
            } @else { <p class="empty">Aucun match à venir.</p> }
          } @else { <p class="empty">Matchs indisponibles.</p> }
        </section>
      </div>
    }
    @if (canViewMedical && (dashboard()?.medical || canViewPlayers || !dashboard())) {
      <p class="mt-5"><a routerLink="/suivi-medical" class="btn-link">Accéder au suivi médical <sfa-icon name="arrow-right" [size]="16" /></a></p>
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
