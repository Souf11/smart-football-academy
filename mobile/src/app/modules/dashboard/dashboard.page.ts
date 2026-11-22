import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { IonContent, IonHeader, IonTitle, IonToolbar } from '@ionic/angular/standalone';
import { Api } from '../../core/api/api';
import { RequestState } from '../../core/api/request-state';
import { dateLabel, daysFrom, timeLabel } from '../../core/date';
import { Match } from '../../core/models/match.model';
import { Team } from '../../core/models/team.model';
import { TrainingSession } from '../../core/models/training.model';
import { AuthService } from '../../core/services/auth.service';
import { MatchService } from '../../core/services/match.service';
import { TrainingService } from '../../core/services/training.service';
import { RequestStatusComponent } from '../../shared/ui/request-status/request-status.component';
import { TeamPickerComponent } from '../../shared/ui/team-picker/team-picker.component';

interface DashboardSummary {
  players?: number;
  teams?: number;
  teamPlayers?: number;
  attendance?: { status: string; data: { attendanceRatePct: number | null } | null };
  finance?: { status: string; data: { currency: string; overdue: number } | null };
  performance?: { status: string; data: { reviewedReports?: number } | null };
}

@Component({
  selector: 'sfa-dashboard',
  standalone: true,
  imports: [RouterLink, IonHeader, IonToolbar, IonTitle, IonContent, RequestStatusComponent, TeamPickerComponent],
  template: `
    <ion-header class="ion-no-border">
      <ion-toolbar color="light"><ion-title>Bonjour{{ firstName() ? ', ' + firstName() : '' }}</ion-title></ion-toolbar>
    </ion-header>
    <ion-content>
      <main class="grid gap-4 px-4 py-4">
        <p class="text-sm text-night-900/65">{{ todayLabel }}</p>
        <sfa-team-picker (teamChange)="select($event)" />
        @if (team(); as selectedTeam) {
          <p class="text-sm text-night-900/65">Saison {{ selectedTeam.season }}</p>
        }
        <sfa-request-status [loading]="summary.loading()" [error]="summary.error()" (retry)="loadSummary()" />
        @if (summary.value(); as counts) {
          <div class="card grid grid-cols-2 gap-4 text-sm">
            @if (counts.teamPlayers !== undefined || counts.players !== undefined) {
              <a routerLink="/tabs/joueurs">Joueurs <strong class="block text-lg">{{ counts.teamPlayers ?? counts.players }}</strong></a>
            }
            @if (counts.attendance; as attendance) {
              <a routerLink="/tabs/entrainements">Présence
                <strong class="block text-lg">{{ attendance.data?.attendanceRatePct != null ? attendance.data?.attendanceRatePct + '%' : '—' }}</strong>
              </a>
            }
            @if (counts.performance?.data?.reviewedReports != null) {
              <a routerLink="/analyse-video">Rapports relus <strong class="block text-lg">{{ counts.performance?.data?.reviewedReports }}</strong></a>
            }
            @if (counts.finance?.data; as finance) {
              <a routerLink="/paiements">Cotisations en retard <strong class="block text-lg">{{ finance.overdue }} {{ finance.currency }}</strong></a>
            }
          </div>
        }
        @if (team()) {
          <section class="card">
            <div class="flex items-center justify-between gap-3">
              <h2 class="font-semibold">Prochains matchs</h2>
              <a routerLink="/tabs/matchs" class="text-sm font-semibold text-pitch">Tous les matchs</a>
            </div>
            <sfa-request-status [loading]="matches.loading()" [error]="matches.error()" (retry)="loadSchedule()" />
            @if (upcomingMatches(); as items) {
              @for (item of items; track item.id) {
                <div class="mt-3 border-t border-night-900/10 pt-3 text-sm">
                  <p class="font-semibold">{{ item.homeTeam }} – {{ item.awayTeam }}</p>
                  <p>{{ dateLabel(item.startsAt) }}, {{ timeLabel(item.startsAt) }} · {{ item.venue }}</p>
                </div>
              } @empty { <p class="mt-3 text-sm">Aucun match prévu dans les 30 prochains jours.</p> }
            }
          </section>
          <section class="card">
            <div class="flex items-center justify-between gap-3">
              <h2 class="font-semibold">Prochaines séances</h2>
              <a routerLink="/tabs/entrainements" class="text-sm font-semibold text-pitch">Toutes les séances</a>
            </div>
            <sfa-request-status [loading]="trainings.loading()" [error]="trainings.error()" (retry)="loadSchedule()" />
            @if (upcomingTrainings(); as items) {
              @for (item of items; track item.id) {
                <div class="mt-3 border-t border-night-900/10 pt-3 text-sm">
                  <p class="font-semibold">{{ item.title }}</p>
                  <p>{{ dateLabel(item.startsAt) }}, {{ timeLabel(item.startsAt) }} · {{ item.location }}</p>
                </div>
              } @empty { <p class="mt-3 text-sm">Aucune séance prévue dans les 30 prochains jours.</p> }
            }
          </section>
        }
      </main>
    </ion-content>
  `,
})
export class DashboardPage {
  private readonly api = inject(Api);
  private readonly auth = inject(AuthService);
  private readonly matchService = inject(MatchService);
  private readonly trainingService = inject(TrainingService);
  readonly team = signal<Team | null>(null);
  readonly firstName = computed(() => this.auth.currentUser()?.firstName ?? '');
  readonly summary = new RequestState<DashboardSummary>();
  readonly matches = new RequestState<Match[]>();
  readonly trainings = new RequestState<TrainingSession[]>();
  readonly upcomingMatches = computed(() => this.matches.value()?.filter((row) => row.status === 'SCHEDULED').slice(0, 3));
  readonly upcomingTrainings = computed(() => this.trainings.value()?.filter((row) => row.status === 'SCHEDULED').slice(0, 3));
  readonly todayLabel = new Date().toLocaleDateString('fr-FR', { weekday: 'long', day: 'numeric', month: 'long' });
  readonly dateLabel = dateLabel;
  readonly timeLabel = timeLabel;

  ionViewWillEnter(): void {
    this.loadSummary();
    this.loadSchedule();
  }

  select(team: Team | null): void {
    this.team.set(team);
    this.loadSummary();
    this.loadSchedule();
  }

  loadSummary(): void {
    const teamId = this.team()?.id;
    const staff = this.auth.hasRole('admin', 'technical_director', 'coach', 'medical', 'analyst');
    const playerId = !staff && this.auth.hasRole('parent', 'player') ? this.auth.currentUser()?.playerIds[0] : undefined;
    if (!playerId && !this.auth.hasRole('admin', 'technical_director', 'medical') && !(teamId && staff)) return;
    this.summary.load(this.api.get<DashboardSummary>('/dashboard', {
      ...(teamId ? { teamId } : {}),
      ...(playerId ? { playerId } : {}),
    }));
  }

  loadSchedule(): void {
    const team = this.team();
    if (!team) {
      this.matches.reset();
      this.trainings.reset();
      return;
    }
    const now = new Date();
    this.matches.load(this.matchService.list(team.id, now, daysFrom(now, 30)));
    this.trainings.load(this.trainingService.list(team.id, now, daysFrom(now, 30)));
  }
}
