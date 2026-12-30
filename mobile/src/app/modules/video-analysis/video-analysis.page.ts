import { Component, computed, inject, signal } from '@angular/core';
import { IonBackButton, IonButtons, IonContent, IonHeader, IonTitle, IonToolbar } from '@ionic/angular/standalone';
import { firstValueFrom, tap } from 'rxjs';
import { apiError } from '../../core/api/api';
import { RequestState } from '../../core/api/request-state';
import { dateLabel } from '../../core/date';
import { Player } from '../../core/models/player.model';
import { Team } from '../../core/models/team.model';
import { JOB_LABELS, VideoAsset, VideoJob, VideoReport } from '../../core/models/video-analysis.model';
import { AuthService } from '../../core/services/auth.service';
import { PlayerService } from '../../core/services/player.service';
import { VideoAnalysisService } from '../../core/services/video-analysis.service';
import { HeatmapPitchComponent } from '../../shared/ui/heatmap-pitch/heatmap-pitch.component';
import { RequestStatusComponent } from '../../shared/ui/request-status/request-status.component';
import { TeamPickerComponent } from '../../shared/ui/team-picker/team-picker.component';

const VIDEO_TYPES: Record<string, string> = { mp4: 'video/mp4', webm: 'video/webm', mov: 'video/quicktime' };

@Component({
  selector: 'sfa-video-analysis',
  standalone: true,
  imports: [IonHeader, IonToolbar, IonTitle, IonButtons, IonBackButton, IonContent, HeatmapPitchComponent, RequestStatusComponent, TeamPickerComponent],
  template: `
    <ion-header class="ion-no-border">
      <ion-toolbar color="light">
        <ion-buttons slot="start"><ion-back-button defaultHref="/tabs/plus" text="" /></ion-buttons>
        <ion-title>Analyse vidéo</ion-title>
      </ion-toolbar>
    </ion-header>
    <ion-content>
      <main class="grid gap-4 px-4 py-4">
        @if (staff()) {
          <sfa-team-picker (teamChange)="selectTeam($event)" />
          @if (team(); as selected) {
            @if (canUpload()) {
              <section class="card">
                <h2 class="font-semibold">Importer une vidéo</h2>
                <label class="mt-3 grid gap-1 text-sm font-medium">Fichier MP4, WebM ou QuickTime
                  <input type="file" class="block max-w-full" accept="video/mp4,video/webm,video/quicktime,.mp4,.webm,.mov"
                    [disabled]="uploading()" (change)="upload(selected, $any($event.target))" />
                </label>
                @if (uploading()) {
                  <progress [value]="progress()" max="100" class="mt-3 w-full" aria-label="Progression de l’envoi"></progress>
                  <p class="text-sm" role="status">{{ progress() < 100 ? 'Envoi : ' + progress() + ' %' : 'Vérification de la vidéo…' }}</p>
                }
                @if (uploadError(); as error) { <p class="mt-2 text-sm text-red-700" role="alert">{{ error }}</p> }
              </section>
            }
            <section class="card">
              <h2 class="font-semibold">Vidéos</h2>
              <sfa-request-status [loading]="assets.loading()" [error]="assets.error()" (retry)="loadAssets(selected)" />
              @if (assets.value(); as items) {
                <ul class="mt-2 divide-y divide-night-900/10">
                  @for (item of items; track item.id) {
                    <li>
                      <button type="button" class="block w-full py-2 text-left text-sm" [attr.aria-pressed]="video()?.id === item.id"
                        [class.text-pitch]="video()?.id === item.id" (click)="selectVideo(item)">
                        {{ item.title }} · {{ dateLabel(item.createdAt) }}
                      </button>
                    </li>
                  } @empty { <li class="py-2 text-sm">Aucune vidéo importée.</li> }
                </ul>
              }
              @if (video(); as item) {
                <div class="mt-3 border-t border-night-900/10 pt-3">
                  <button type="button" class="text-sm font-semibold text-pitch" (click)="selectVideo(item); loadReports()">Actualiser les analyses</button>
                  <sfa-request-status [loading]="jobs.loading()" [error]="jobs.error()" (retry)="selectVideo(item)" />
                  @if (jobs.value(); as items) {
                    @for (job of items; track job.id) {
                      <p class="pt-2 text-sm">{{ jobLabels[job.status] }} · {{ dateLabel(job.createdAt) }}@if (job.error) { <br />{{ job.error }} }</p>
                    } @empty { <p class="pt-2 text-sm">Aucune analyse pour cette vidéo.</p> }
                  }
                </div>
              }
            </section>
          }
        } @else if (family()) {
          <sfa-request-status [loading]="players.loading()" [error]="players.error()" (retry)="ionViewWillEnter()" />
          @if (players.value(); as items) {
            @if (items.length) {
              <label class="grid gap-1 text-sm font-semibold">Joueur
                <select class="input-field" (change)="selectPlayer($any($event.target).value)">
                  @for (player of items; track player.id) {
                    <option [value]="player.id" [selected]="player.id === familyPlayerId()">{{ player.firstName }} {{ player.lastName }}</option>
                  }
                </select>
              </label>
            } @else { <p class="text-sm">Aucun joueur rattaché à votre compte.</p> }
          }
        }
        @if (team() || familyPlayerId()) {
          <section class="card">
            <h2 class="font-semibold">Rapports</h2>
            <sfa-request-status [loading]="reports.loading()" [error]="reports.error()" (retry)="loadReports()" />
            @if (reports.value(); as items) {
              @if (items.length) {
                <label class="mt-3 grid gap-1 text-sm font-semibold">Rapport
                  <select class="input-field" (change)="openReport($any($event.target).value)">
                    @for (item of items; track item.id) {
                      <option [value]="item.id" [selected]="item.id === reportId()">{{ item.stats.playerName }} · {{ item.matchLabel }}</option>
                    }
                  </select>
                </label>
              } @else { <p class="mt-3 text-sm">Aucun rapport disponible.</p> }
            }
            @if (report(); as item) {
              <p class="mb-3 mt-4 text-sm">{{ dateLabel(item.completedAt) }} · {{ item.reviewedByCoach ? 'Publié' : 'En attente de validation' }}</p>
              @if (item.stats.thumbnail) {
                <img class="mb-3 h-24 w-24 rounded-xl object-cover" [src]="'data:image/jpeg;base64,' + item.stats.thumbnail" alt="Joueur tel qu’il apparaît dans la vidéo" />
              }
              @if (item.calibrated !== false && item.stats.heatZones.length) { <sfa-heatmap-pitch [zones]="item.stats.heatZones" /> }
              <dl class="mt-3 grid grid-cols-2 gap-2 text-sm">
                @for (metric of metrics(item); track metric.label) {
                  <div><dt>{{ metric.label }}</dt><dd class="font-semibold">{{ metric.value }}</dd></div>
                } @empty { <p class="col-span-2">Le terrain n’a pas été repéré sur cette vidéo : distances et vitesses ne sont pas mesurées. Un membre du staff peut le faire depuis l’application web.</p> }
              </dl>
              @if (item.stats.aiSummary) { <p class="mt-3 whitespace-pre-wrap text-sm">{{ item.stats.aiSummary }}</p> }
              @if (canReview()) {
                <div class="mt-4 grid gap-2 border-t border-night-900/10 pt-3">
                  <sfa-request-status [loading]="players.loading()" [error]="players.error()" (retry)="loadRoster(item.teamId)" />
                  @if (players.value(); as roster) {
                    <label class="grid gap-1 text-sm font-semibold">Joueur identifié
                      <select class="input-field" (change)="identificationId.set($any($event.target).value)">
                        <option value="" [selected]="!identificationId()">Sélectionner un joueur</option>
                        @for (player of roster; track player.id) {
                          <option [value]="player.id" [selected]="player.id === identificationId()">{{ player.firstName }} {{ player.lastName }} · n° {{ player.jerseyNumber }}</option>
                        }
                      </select>
                    </label>
                    <button type="button" class="btn-secondary" [disabled]="!identificationId() || saving()" (click)="identify(item)">Valider l’identité</button>
                  }
                  @if (item.identificationValidated && !item.reviewedByCoach) {
                    <button type="button" class="btn-primary" [disabled]="saving()" (click)="publish(item)">Publier le rapport</button>
                  }
                  @if (reportError(); as error) { <p class="text-sm text-red-700" role="alert">{{ error }}</p> }
                </div>
              }
            }
          </section>
        }
      </main>
    </ion-content>
  `,
})
export class VideoAnalysisPage {
  private readonly auth = inject(AuthService);
  private readonly service = inject(VideoAnalysisService);
  private readonly playerService = inject(PlayerService);
  readonly staff = computed(() => this.auth.hasRole('admin', 'technical_director', 'coach', 'medical', 'analyst'));
  readonly family = computed(() => !this.staff() && this.auth.hasRole('player', 'parent'));
  readonly canUpload = computed(() => this.auth.hasRole('technical_director', 'coach', 'analyst'));
  readonly canReview = computed(() => this.auth.hasRole('technical_director', 'coach'));
  readonly team = signal<Team | null>(null);
  readonly video = signal<VideoAsset | null>(null);
  readonly familyPlayerId = signal<string | null>(null);
  readonly reportId = signal<string | null>(null);
  readonly identificationId = signal('');
  readonly assets = new RequestState<VideoAsset[]>();
  readonly jobs = new RequestState<VideoJob[]>();
  readonly reports = new RequestState<VideoReport[]>();
  readonly players = new RequestState<Player[]>();
  readonly report = computed(() => this.reports.value()?.find((item) => item.id === this.reportId()));
  readonly jobLabels = JOB_LABELS;
  readonly dateLabel = dateLabel;
  readonly uploading = signal(false);
  readonly progress = signal(0);
  readonly uploadError = signal<string | null>(null);
  readonly saving = signal(false);
  readonly reportError = signal<string | null>(null);

  /** Only what was really measured. */
  metrics({ stats }: VideoReport): { label: string; value: string }[] {
    const format = (value: number, digits = 1) => value.toLocaleString('fr-FR', { maximumFractionDigits: digits });
    const entries: [string, number | null, (value: number) => string][] = [
      ['Distance', stats.distanceKm, (v) => v < 1 ? `${format(v * 1000, 0)} m` : `${format(v, 2)} km`],
      ['Sprints', stats.sprints, (v) => format(v, 0)],
      ['Vitesse max.', stats.topSpeedKmh, (v) => `${format(v)} km/h`],
      ['Possession', stats.teamPossessionPct, (v) => `${format(v, 0)} %`],
      ['Passes', stats.passes, (v) => format(v, 0)],
      ['Tirs', stats.shots, (v) => format(v, 0)],
    ];
    return entries.flatMap(([label, value, text]) => value === null ? [] : [{ label, value: text(value) }]);
  }

  ionViewWillEnter(): void {
    if (this.family()) this.players.load(this.playerService.listAssigned().pipe(tap((players) => this.selectPlayer(players[0]?.id ?? null))));
  }

  selectTeam(team: Team | null): void {
    this.team.set(team);
    this.video.set(null);
    this.jobs.reset();
    this.uploadError.set(null);
    if (team) this.loadAssets(team);
    else this.assets.reset();
    this.loadReports();
  }

  loadAssets(team: Team): void {
    this.assets.load(this.service.assets(team.id));
  }

  selectVideo(video: VideoAsset): void {
    this.video.set(video);
    this.jobs.load(this.service.jobs(video.id));
  }

  selectPlayer(playerId: string | null): void {
    this.familyPlayerId.set(playerId);
    this.loadReports();
  }

  loadReports(): void {
    const team = this.team();
    const player = this.familyPlayerId();
    const request = team ? this.service.teamReports(team.id) : player ? this.service.playerReports(player) : null;
    if (!request) {
      this.reports.reset();
      return;
    }
    this.reports.load(request.pipe(tap((reports) => {
      const item = reports.find((entry) => entry.id === this.reportId()) ?? reports[0];
      this.selectReport(item);
    })));
  }

  openReport(id: string): void {
    this.selectReport(this.reports.value()?.find((item) => item.id === id));
  }

  loadRoster(teamId: string): void {
    this.players.load(this.playerService.list(teamId));
  }

  async upload(team: Team, input: HTMLInputElement): Promise<void> {
    const file = input.files?.[0];
    input.value = '';
    if (!file || this.uploading()) return;
    const type = Object.values(VIDEO_TYPES).includes(file.type) ? file.type : VIDEO_TYPES[file.name.split('.').pop()?.toLowerCase() ?? ''];
    this.uploadError.set(null);
    if (!type || !file.size) {
      this.uploadError.set('Sélectionnez une vidéo MP4, WebM ou QuickTime valide.');
      return;
    }
    this.progress.set(0);
    this.uploading.set(true);
    try {
      const asset = await firstValueFrom(this.service.upload(team, file, type, (percent) => this.progress.set(percent)));
      if (team.id === this.team()?.id) {
        this.loadAssets(team);
        this.selectVideo(asset);
      }
    } catch (error) {
      if (team.id === this.team()?.id) this.uploadError.set(apiError(error));
    } finally {
      this.uploading.set(false);
    }
  }

  identify(report: VideoReport): void {
    const player = this.players.value()?.find((item) => item.id === this.identificationId());
    if (player) void this.save(() => firstValueFrom(this.service.identify(report, player)));
  }

  publish(report: VideoReport): void {
    void this.save(() => firstValueFrom(this.service.review(report)));
  }

  private selectReport(report: VideoReport | undefined): void {
    this.reportId.set(report?.id ?? null);
    this.identificationId.set(report?.stats.playerId ?? '');
    this.reportError.set(null);
    if (report && this.canReview()) this.loadRoster(report.teamId);
  }

  private async save(request: () => Promise<VideoReport>): Promise<void> {
    if (this.saving()) return;
    this.saving.set(true);
    this.reportError.set(null);
    try {
      const updated = await request();
      this.reports.value.update((items) => items?.map((item) => item.id === updated.id ? updated : item) ?? null);
    } catch (error) {
      this.reportError.set(apiError(error));
    } finally {
      this.saving.set(false);
    }
  }
}
