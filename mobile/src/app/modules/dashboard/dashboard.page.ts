import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { IonContent, IonHeader, IonIcon, IonTitle, IonToolbar } from '@ionic/angular/standalone';
import { AuthService } from '../../core/services/auth.service';
import { TeamService } from '../../core/services/team.service';
import { TrainingService } from '../../core/services/training.service';
import { MatchService } from '../../core/services/match.service';
import { PaymentService } from '../../core/services/payment.service';
import { VideoAnalysisService } from '../../core/services/video-analysis.service';
import { HeatmapPitchComponent } from '../../shared/ui/heatmap-pitch/heatmap-pitch.component';

@Component({
  selector: 'sfa-dashboard',
  standalone: true,
  imports: [CommonModule, RouterLink, IonHeader, IonToolbar, IonTitle, IonContent, IonIcon, HeatmapPitchComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ion-header class="ion-no-border">
      <ion-toolbar color="light">
        <ion-title class="font-display text-xl font-bold uppercase">Bonjour, {{ firstName() }}</ion-title>
      </ion-toolbar>
    </ion-header>

    <ion-content [fullscreen]="true">
      <div class="flex flex-col gap-4 px-4 py-4">
        <p class="-mt-1 text-sm text-night-900/55">{{ todayLabel }} · {{ team().category }} · Saison 2026/27</p>

        <div class="grid grid-cols-2 gap-3">
          <div class="card">
            <p class="text-xs text-night-900/55">Joueurs</p>
            <p class="mt-1 font-display text-3xl font-bold text-night-900">{{ team().playerCount }}</p>
            <p class="text-xs text-night-900/50">{{ team().category }}</p>
          </div>
          <div class="card">
            <p class="text-xs text-night-900/55">Présence</p>
            <p class="mt-1 font-display text-3xl font-bold text-night-900">{{ attendanceRate }} %</p>
            <div class="mt-2 h-1.5 w-full overflow-hidden rounded-full bg-night-900/8">
              <div class="h-full rounded-full bg-pitch" [style.width.%]="attendanceRate"></div>
            </div>
          </div>
        </div>

        <div class="rounded-2xl bg-night-900 p-5 text-white shadow-sm">
          <div class="flex items-center justify-between">
            <div>
              <p class="text-sm text-white/70">Prochain match</p>
              <p class="mt-1 font-display text-3xl font-bold text-amber-600">{{ upcomingMatch().shortDateLabel }}</p>
              <p class="mt-1 text-sm text-white/60">{{ upcomingMatch().venue }} · 31 octobre</p>
            </div>
            <a routerLink="/matchs" class="flex h-10 w-10 items-center justify-center rounded-full bg-white/10">
              <ion-icon name="football-outline" class="text-lg text-amber-600" />
            </a>
          </div>
        </div>

        <div class="card flex items-center justify-between">
          <div>
            <p class="font-semibold text-night-900">{{ upcomingMatch().noResponseCount }} convocations sans réponse</p>
            <p class="text-sm text-night-900/50">Relancez les parents concernés.</p>
          </div>
          <a routerLink="/matchs" class="shrink-0 text-sm font-semibold text-pitch">Voir</a>
        </div>

        <div class="card p-0">
          <div class="flex items-center justify-between px-4 pt-4">
            <h2 class="font-display text-lg font-bold uppercase tracking-wide text-night-900">Prochaines séances</h2>
            <a routerLink="/tabs/entrainements" class="text-sm font-semibold text-pitch">Tout voir</a>
          </div>
          <div class="mt-2 flex flex-col divide-y divide-night-900/6 px-4 pb-2">
            @for (session of upcomingSessions(); track session.id) {
              <div class="flex items-center justify-between gap-3 py-3">
                <div class="flex items-center gap-3">
                  <div class="flex h-11 w-11 flex-col items-center justify-center rounded-xl bg-mist text-center">
                    <span class="text-[9px] font-bold uppercase text-night-900/50">{{ session.dayLabel }}</span>
                    <span class="font-display text-base font-bold leading-none text-night-900">{{ session.dayNumber }}</span>
                  </div>
                  <div class="min-w-0">
                    <p class="truncate font-semibold text-night-900">{{ session.title }}</p>
                    <p class="text-xs text-night-900/50">{{ session.time }} · {{ session.location }}</p>
                  </div>
                </div>
              </div>
            }
          </div>
        </div>

        <div class="card">
          <div class="mb-3 flex items-center justify-between">
            <h2 class="font-display text-lg font-bold uppercase tracking-wide text-night-900">Dernière analyse vidéo</h2>
            @if (report().reviewedByCoach) {
              <span class="pill bg-pitch-50 text-pitch-700">
                <ion-icon name="checkmark-outline" class="text-xs" />
                Relu
              </span>
            }
          </div>
          <sfa-heatmap-pitch [zones]="report().heatZones" />
          <div class="mt-3 flex items-center justify-between">
            <p class="text-sm text-night-900/50">Carte de chaleur, passes, tirs</p>
            <a routerLink="/analyse-video" class="whitespace-nowrap text-sm font-semibold text-pitch">Ouvrir</a>
          </div>
        </div>

        <div class="card">
          <h2 class="mb-3 font-display text-lg font-bold uppercase tracking-wide text-night-900">À traiter</h2>
          <div class="flex flex-col divide-y divide-night-900/6">
            <a routerLink="/paiements" class="flex items-center justify-between gap-3 py-3">
              <div class="flex items-center gap-3">
                <div class="flex h-9 w-9 items-center justify-center rounded-xl bg-amber-50 text-amber-600">
                  <ion-icon name="card-outline" class="text-base" />
                </div>
                <p class="font-semibold text-night-900">{{ overdueCount() }} cotisations en retard</p>
              </div>
              <ion-icon name="chevron-forward-outline" class="text-night-900/30" />
            </a>
            <a routerLink="/tabs/joueurs" class="flex items-center justify-between gap-3 py-3">
              <div class="flex items-center gap-3">
                <div class="flex h-9 w-9 items-center justify-center rounded-xl bg-pitch-50 text-pitch">
                  <ion-icon name="trending-up-outline" class="text-base" />
                </div>
                <p class="font-semibold text-night-900">Charge élevée pour 2 joueurs</p>
              </div>
              <ion-icon name="chevron-forward-outline" class="text-night-900/30" />
            </a>
          </div>
        </div>
      </div>
    </ion-content>
  `,
})
export class DashboardPage {
  private readonly auth = inject(AuthService);
  private readonly teamService = inject(TeamService);
  private readonly trainingService = inject(TrainingService);
  private readonly matchService = inject(MatchService);
  private readonly paymentService = inject(PaymentService);
  private readonly videoService = inject(VideoAnalysisService);

  readonly todayLabel = this.trainingService.today.toLocaleDateString('fr-FR', {
    weekday: 'long',
    day: 'numeric',
    month: 'long',
  });

  readonly firstName = computed(() => this.auth.currentUser()?.firstName ?? '');
  readonly team = computed(() => this.teamService.teams().find((t) => t.isOwn) ?? this.teamService.teams()[0]);
  readonly attendanceRate = 91;

  readonly upcomingMatch = this.matchService.upcoming;
  readonly report = this.videoService.report;
  readonly overdueCount = this.paymentService.overdueInvoiceCount;

  private readonly dayLabels = ['Dim', 'Lun', 'Mar', 'Mer', 'Jeu', 'Ven', 'Sam'];

  readonly upcomingSessions = computed(() =>
    this.trainingService
      .sessions()
      .filter((s) => s.kind !== 'other')
      .map((s) => {
        const date = new Date(s.date);
        return { ...s, dayLabel: this.dayLabels[date.getDay()], dayNumber: date.getDate() };
      })
  );
}
