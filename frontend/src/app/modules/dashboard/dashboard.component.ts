import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';
import { TeamService } from '../../core/services/team.service';
import { TrainingService } from '../../core/services/training.service';
import { MatchService } from '../../core/services/match.service';
import { PaymentService } from '../../core/services/payment.service';
import { VideoAnalysisService } from '../../core/services/video-analysis.service';
import { IconComponent } from '../../shared/ui/icon/icon.component';
import { AvatarComponent } from '../../shared/ui/avatar/avatar.component';
import { HeatmapPitchComponent } from '../../shared/ui/heatmap-pitch/heatmap-pitch.component';

@Component({
  selector: 'sfa-dashboard',
  standalone: true,
  imports: [CommonModule, RouterLink, IconComponent, AvatarComponent, HeatmapPitchComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="mb-8 flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
      <div>
        <p class="text-sm text-night-900/55">{{ todayLabel }} · {{ team().category }} · Saison 2026/27</p>
        <h1 class="font-display text-[2.6rem] font-extrabold uppercase leading-none tracking-tight text-night-900">
          Bonjour, Coach {{ firstName() }}
        </h1>
      </div>
      <div class="flex items-center gap-3">
        <button type="button" class="flex h-11 w-11 items-center justify-center rounded-xl border border-night-900/10 bg-white text-night-900/60 hover:text-night-900">
          <sfa-icon name="search" [size]="18" />
        </button>
        <button type="button" class="flex h-11 w-11 items-center justify-center rounded-xl border border-night-900/10 bg-white text-night-900/60 hover:text-night-900">
          <sfa-icon name="bell" [size]="18" />
        </button>
        <div class="flex items-center gap-2.5 rounded-xl border border-night-900/10 bg-white py-1.5 pl-1.5 pr-4">
          <sfa-avatar [initials]="initials()" [size]="38" />
          <div class="leading-tight">
            <p class="text-sm font-semibold text-night-900">{{ fullName() }}</p>
            <p class="text-xs capitalize text-night-900/50">{{ roleLabel() }}</p>
          </div>
        </div>
      </div>
    </div>

    <div class="grid grid-cols-1 gap-5 sm:grid-cols-2 xl:grid-cols-4">
      <div class="card">
        <p class="text-sm text-night-900/55">Joueurs de l'équipe</p>
        <p class="mt-2 font-display text-4xl font-bold text-night-900">{{ team().playerCount }}</p>
        <p class="mt-1 text-sm text-night-900/50">{{ team().category }} · saison en cours</p>
      </div>

      <div class="card">
        <p class="text-sm text-night-900/55">Présence aux séances</p>
        <p class="mt-2 font-display text-4xl font-bold text-night-900">{{ attendanceRate }} %</p>
        <div class="mt-3 h-2 w-full overflow-hidden rounded-full bg-night-900/8">
          <div class="h-full rounded-full bg-pitch" [style.width.%]="attendanceRate"></div>
        </div>
      </div>

      <div class="card">
        <p class="text-sm text-night-900/55">Convocations sans réponse</p>
        <p class="mt-2 font-display text-4xl font-bold text-night-900">{{ upcomingMatch().noResponseCount }}</p>
        <a routerLink="/matchs" class="mt-1 inline-block text-sm font-semibold text-pitch">Relancer les parents</a>
      </div>

      <div class="rounded-2xl bg-night-900 p-6 text-white shadow-card">
        <p class="text-sm text-white/70">Prochain match</p>
        <p class="mt-2 font-display text-4xl font-bold text-amber-600">{{ upcomingMatch().shortDateLabel }}</p>
        <p class="mt-1 text-sm text-white/60">{{ upcomingMatch().venue }} · 31 octobre</p>
      </div>
    </div>

    <div class="mt-6 grid grid-cols-1 gap-6 xl:grid-cols-5">
      <div class="card xl:col-span-3">
        <div class="mb-4 flex items-center justify-between">
          <h2 class="font-display text-xl font-bold uppercase tracking-wide text-night-900">Prochaines séances</h2>
          <a routerLink="/entrainements" class="text-sm font-semibold text-pitch">Voir le calendrier</a>
        </div>
        <div class="flex flex-col divide-y divide-night-900/8">
          @for (session of upcomingSessions(); track session.id) {
            <div class="flex items-center justify-between gap-4 py-3.5">
              <div class="flex items-center gap-4">
                <div class="flex h-12 w-12 flex-col items-center justify-center rounded-xl bg-mist text-center">
                  <span class="text-[10px] font-bold uppercase text-night-900/50">{{ session.dayLabel }}</span>
                  <span class="font-display text-lg font-bold leading-none text-night-900">{{ session.dayNumber }}</span>
                </div>
                <div>
                  <p class="font-semibold text-night-900">{{ session.title }}</p>
                  <p class="text-sm text-night-900/50">{{ session.time }} · {{ session.location }}</p>
                </div>
              </div>
              <a [routerLink]="session.kind === 'match' ? '/matchs' : '/entrainements'" class="whitespace-nowrap text-sm font-semibold text-pitch">
                {{ session.kind === 'match' ? 'Composition' : "Faire l'appel" }}
              </a>
            </div>
          }
        </div>
      </div>

      <div class="card xl:col-span-2">
        <div class="mb-4 flex items-center justify-between">
          <h2 class="font-display text-xl font-bold uppercase tracking-wide text-night-900">Dernière analyse vidéo</h2>
          @if (report().reviewedByCoach) {
            <span class="pill bg-pitch-50 text-pitch-700">
              <sfa-icon name="check" [size]="12" [strokeWidth]="2.6" />
              Rapport relu par le coach
            </span>
          }
        </div>
        <sfa-heatmap-pitch [zones]="report().heatZones" />
        <div class="mt-3 flex items-center justify-between">
          <p class="text-sm text-night-900/50">Match {{ team().category }} · carte de chaleur, passes, tirs</p>
          <a routerLink="/analyse-video" class="whitespace-nowrap text-sm font-semibold text-pitch">Ouvrir le rapport</a>
        </div>
      </div>
    </div>

    <div class="card mt-6">
      <h2 class="mb-4 font-display text-xl font-bold uppercase tracking-wide text-night-900">À traiter</h2>
      <div class="flex flex-col divide-y divide-night-900/8">
        <div class="flex items-center justify-between gap-4 py-3.5">
          <div class="flex items-center gap-4">
            <div class="flex h-10 w-10 items-center justify-center rounded-xl bg-amber-50 text-amber-600">
              <sfa-icon name="credit-card" [size]="18" />
            </div>
            <div>
              <p class="font-semibold text-night-900">{{ overdueCount() }} cotisations en retard</p>
              <p class="text-sm text-night-900/50">Une relance automatique peut être envoyée aux parents concernés.</p>
            </div>
          </div>
          <a routerLink="/paiements" class="text-sm font-semibold text-pitch">Voir</a>
        </div>
        <div class="flex items-center justify-between gap-4 py-3.5">
          <div class="flex items-center gap-4">
            <div class="flex h-10 w-10 items-center justify-center rounded-xl bg-pitch-50 text-pitch">
              <sfa-icon name="trending-up" [size]="18" />
            </div>
            <div>
              <p class="font-semibold text-night-900">Charge d'entraînement élevée pour 2 joueurs</p>
              <p class="text-sm text-night-900/50">Aide à la décision uniquement, jamais un diagnostic médical.</p>
            </div>
          </div>
          <a routerLink="/joueurs" class="text-sm font-semibold text-pitch">Voir</a>
        </div>
      </div>
    </div>
  `,
})
export class DashboardComponent {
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
    year: 'numeric',
  });

  readonly firstName = computed(() => this.auth.currentUser()?.firstName ?? '');
  readonly fullName = computed(() => {
    const user = this.auth.currentUser();
    return user ? `${user.firstName} ${user.lastName}` : '';
  });
  readonly initials = computed(() => {
    const user = this.auth.currentUser();
    return user ? `${user.firstName.charAt(0)}${user.lastName.charAt(0)}`.toUpperCase() : '';
  });
  readonly roleLabel = computed(() => {
    const role = this.auth.currentUser()?.role;
    return role === 'admin' ? 'Administrateur' : role === 'coach' ? 'Coach' : role === 'parent' ? 'Parent' : 'Joueur';
  });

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
        return {
          ...s,
          dayLabel: this.dayLabels[date.getDay()],
          dayNumber: date.getDate(),
        };
      })
  );
}
