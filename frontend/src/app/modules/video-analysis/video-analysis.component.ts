import { DatePipe, DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { Observable, catchError, exhaustMap, finalize, of, switchMap, takeWhile, timer } from 'rxjs';
import { downloadFile, requestError } from '../../core/api/feature-api';
import { Player } from '../../core/models/player.model';
import { VideoAsset, VideoJob, VideoJobStatus, VideoReport } from '../../core/models/video-analysis.model';
import { AuthService } from '../../core/services/auth.service';
import { PlayerService } from '../../core/services/player.service';
import { TeamService } from '../../core/services/team.service';
import { VideoAnalysisService } from '../../core/services/video-analysis.service';
import { HeatmapPitchComponent } from '../../shared/ui/heatmap-pitch/heatmap-pitch.component';
import { PageHeaderComponent } from '../../shared/ui/page-header/page-header.component';

const JOB_STATUS: Record<VideoJobStatus, string> = {
  QUEUED: 'En attente', DISPATCHED: 'Traitement en cours', SUCCEEDED: 'Terminée', FAILED: 'Échec',
};
const running = (job: VideoJob) => job.status === 'QUEUED' || job.status === 'DISPATCHED';

@Component({
  selector: 'sfa-video-analysis',
  standalone: true,
  imports: [DatePipe, DecimalPipe, FormsModule, HeatmapPitchComponent, PageHeaderComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sfa-page-header title="Analyse vidéo">
      @if (canUpload()) {
        <button type="button" class="btn-primary" [disabled]="!scopeId() || progress() !== null" (click)="uploadOpen.set(!uploadOpen())">
          {{ uploadOpen() ? 'Fermer' : 'Importer une vidéo' }}
        </button>
      }
    </sfa-page-header>

    @if (isStaff()) {
      <label class="mb-4 block max-w-80 text-sm font-semibold">Équipe
        <select class="input-field mt-1" [ngModel]="scopeId()" (ngModelChange)="changeScope($event)" [disabled]="progress() !== null">
          <option value="" disabled>Choisir une équipe</option>
          @for (team of teams.teams(); track team.id) { <option [value]="team.id">{{ team.name }}</option> }
        </select>
      </label>
    } @else {
      <label class="mb-4 block max-w-80 text-sm font-semibold">Joueur
        <select class="input-field mt-1" [ngModel]="scopeId()" (ngModelChange)="changeScope($event)">
          <option value="" disabled>Choisir un joueur</option>
          @for (player of players(); track player.id) { <option [value]="player.id">{{ player.firstName }} {{ player.lastName }}</option> }
        </select>
      </label>
    }

    @if (error()) { <p class="mb-4 text-sm text-rose-700" role="alert">{{ error() }}</p> }
    @if (matchId()) {
      <div class="mb-4 flex flex-wrap items-center gap-3 text-sm">
        <span>{{ matchLabel() || 'Match sélectionné' }}</span>
        <button class="btn-secondary" type="button" [disabled]="progress() !== null" (click)="clearMatchFilter()">Afficher toutes les analyses</button>
      </div>
    }

    @if (uploadOpen()) {
      <form class="card mb-4 grid gap-3 sm:grid-cols-2" #uploadForm="ngForm" (ngSubmit)="upload(fileInput)">
        <label class="text-sm font-semibold">Titre de la vidéo
          <input class="input-field mt-1" name="title" [(ngModel)]="title" maxlength="200" required [disabled]="progress() !== null" />
        </label>
        <label class="text-sm font-semibold">Fichier vidéo
          <input #fileInput class="input-field mt-1" type="file" accept="video/mp4,video/webm,video/quicktime,.mp4,.webm,.mov" (change)="hasFile.set(!!fileInput.files?.length)" [disabled]="progress() !== null" />
        </label>
        @if (progress() !== null) {
          <div class="col-span-full flex flex-wrap items-center gap-2">
            <progress class="w-full max-w-96" [value]="progress()" max="100" aria-label="Téléversement"></progress>
            <span class="text-sm" role="status">{{ progress() }} %</span>
            <button class="btn-secondary" type="button" (click)="cancelUpload()">Interrompre</button>
          </div>
        } @else {
          <button class="btn-primary justify-self-start" type="submit" [disabled]="uploadForm.invalid || !hasFile()">Importer et lancer l’analyse</button>
        }
      </form>
    }

    @if (isStaff()) {
      <section class="card mb-4">
        <h2 class="mb-2 font-display text-xl font-bold">Vidéos</h2>
        @if (loading()) { <p class="text-sm text-night-900/65" role="status">Chargement des vidéos…</p> }
        @else {
          <ul class="divide-y">
            @for (video of filteredVideos(); track video.id) {
              <li><button type="button" class="flex w-full items-center justify-between gap-2 py-3 text-left text-sm" [attr.aria-pressed]="videoId() === video.id" [class.text-pitch-700]="videoId() === video.id" (click)="selectVideo(video.id)">
                <strong>{{ video.title }}</strong><span>{{ video.createdAt | date:'dd/MM/yyyy' }}</span>
              </button></li>
            } @empty { <li class="py-2 text-sm text-night-900/65">Aucune vidéo disponible.</li> }
          </ul>
        }
      </section>

      @if (selectedVideo(); as video) {
        <section class="card mb-4">
          <div class="mb-3 flex flex-wrap items-center justify-between gap-3">
            <h2 class="font-display text-xl font-bold">{{ video.title }}</h2>
            <div class="flex flex-wrap gap-2">
              <button type="button" class="btn-secondary" (click)="play(video.id)" [disabled]="busy()">Lire la vidéo</button>
              @if (canUpload()) {
                <button type="button" class="btn-secondary" (click)="analyze(video.id)" [disabled]="busy() || jobsLoading() || hasRunningJob()">Relancer l’analyse</button>
              }
              @if (canDelete()) {
                <button type="button" class="btn-secondary text-rose-700" (click)="deleteVideo(video.id)" [disabled]="busy()">Supprimer</button>
              }
            </div>
          </div>
          @if (playback(); as url) {
            <video class="mb-3 max-h-96 w-full rounded-lg bg-night-900" [src]="url" controls playsinline preload="metadata"></video>
          }
          <h3 class="font-semibold">Historique des analyses</h3>
          <ul class="divide-y text-sm">
            @for (job of jobs(); track job.id) {
              <li class="flex justify-between gap-2 py-2"><span>{{ job.createdAt | date:'dd/MM/yyyy HH:mm' }}</span><strong>{{ jobLabels[job.status] }}</strong></li>
            } @empty { <li class="py-2 text-night-900/65">{{ jobsLoading() ? 'Chargement…' : 'Aucune analyse enregistrée.' }}</li> }
          </ul>
        </section>
      }
    }

    <section class="card">
      <div class="mb-2 flex items-center justify-between gap-2">
        <h2 class="font-display text-xl font-bold">Rapports</h2>
        <button class="btn-secondary" type="button" (click)="refreshReports()" [disabled]="reportsLoading() || !scopeId()">Actualiser</button>
      </div>
      @if (reportsLoading()) { <p class="text-sm text-night-900/65" role="status">Chargement des rapports…</p> }
      @else {
        <ul class="divide-y">
          @for (report of filteredReports(); track report.id) {
            <li><button class="flex w-full flex-wrap items-center justify-between gap-2 py-3 text-left text-sm" type="button" [attr.aria-pressed]="reportId() === report.id" (click)="selectReport(report)">
              <strong>{{ report.stats.playerName }} · {{ report.matchLabel }}</strong>
              <span>{{ report.completedAt | date:'dd/MM/yyyy' }} · {{ report.reviewedByCoach ? 'Validé' : 'À vérifier' }}</span>
            </button></li>
          } @empty { <li class="py-2 text-sm text-night-900/65">Aucun rapport disponible.</li> }
        </ul>
      }

      @if (selectedReport(); as report) {
        <div class="mt-4 border-t pt-4">
          <div class="mb-4 flex flex-wrap items-center justify-between gap-3">
            <div>
              <h3 class="font-display text-xl font-bold">{{ report.stats.playerName }}</h3>
              <p class="text-sm text-night-900/65">{{ report.matchLabel }} · {{ report.category }}</p>
            </div>
            <button class="btn-secondary" type="button" (click)="exportReport(report.id)" [disabled]="busy()">Exporter PDF</button>
          </div>
          @if (report.stats.heatZones.length) { <sfa-heatmap-pitch [zones]="report.stats.heatZones" /> }
          <dl class="my-4 grid grid-cols-2 gap-3 sm:grid-cols-3">
            <div><dt class="text-sm">Distance</dt><dd class="font-bold">{{ report.stats.distanceKm | number:'1.1-2' }} km</dd></div>
            <div><dt class="text-sm">Sprints</dt><dd class="font-bold">{{ report.stats.sprints }}</dd></div>
            <div><dt class="text-sm">Vitesse maximale</dt><dd class="font-bold">{{ report.stats.topSpeedKmh | number:'1.1-2' }} km/h</dd></div>
            <div><dt class="text-sm">Passes</dt><dd class="font-bold">{{ report.stats.passes }}</dd></div>
            <div><dt class="text-sm">Tirs</dt><dd class="font-bold">{{ report.stats.shots }}</dd></div>
            <div><dt class="text-sm">Possession de l’équipe</dt><dd class="font-bold">{{ report.stats.teamPossessionPct | number:'1.0-2' }} %</dd></div>
          </dl>
          @if (report.stats.aiSummary) { <p class="whitespace-pre-line text-sm">{{ report.stats.aiSummary }}</p> }
          @if (canReview() && !report.reviewedByCoach) {
            <form class="mt-4 flex flex-wrap items-end gap-2 border-t pt-4" #identifyForm="ngForm" (ngSubmit)="identify(report)">
              <label class="text-sm font-semibold">Joueur
                <select class="input-field mt-1 min-w-44" name="identifiedPlayer" [(ngModel)]="identifiedPlayer" required>
                  <option value="">Choisir un joueur</option>
                  @for (player of players(); track player.id) { <option [value]="player.id">{{ player.firstName }} {{ player.lastName }}</option> }
                </select>
              </label>
              <label class="text-sm font-semibold">Numéro
                <input class="input-field mt-1 w-24" type="number" min="1" max="99" name="jersey" [(ngModel)]="jersey" required />
              </label>
              <button type="submit" class="btn-secondary" [disabled]="busy() || identifyForm.invalid">{{ report.identificationValidated ? 'Corriger l’identité' : 'Valider l’identité' }}</button>
              @if (report.identificationValidated) { <button type="button" class="btn-primary" (click)="review(report)" [disabled]="busy()">Publier le rapport</button> }
            </form>
          }
        </div>
      }
    </section>
  `,
})
export class VideoAnalysisComponent {
  private readonly api = inject(VideoAnalysisService);
  private readonly auth = inject(AuthService);
  private readonly playerApi = inject(PlayerService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly route = inject(ActivatedRoute);
  private uploadController?: AbortController;
  private destroyed = false;
  readonly teams = inject(TeamService);
  readonly error = signal('');
  readonly busy = signal(false);
  readonly loading = signal(false);
  readonly reportsLoading = signal(false);
  readonly jobsLoading = signal(false);
  readonly uploadOpen = signal(false);
  readonly hasFile = signal(false);
  readonly progress = signal<number | null>(null);
  readonly videos = signal<VideoAsset[]>([]);
  readonly matchId = signal('');
  readonly matchLabel = signal('');
  readonly reports = signal<VideoReport[]>([]);
  readonly jobs = signal<VideoJob[]>([]);
  readonly players = signal<Player[]>([]);
  readonly playback = signal('');
  readonly scopeId = signal('');
  readonly videoId = signal('');
  readonly reportId = signal('');
  readonly selectedVideo = computed(() => this.videos().find((item) => item.id === this.videoId()));
  readonly filteredVideos = computed(() => this.videos().filter((item) => !this.matchId() || item.matchId === this.matchId()));
  readonly filteredReports = computed(() => this.reports().filter((item) =>
    (!this.videoId() || item.videoId === this.videoId()) && (!this.matchId() || item.matchId === this.matchId()),
  ));
  readonly selectedReport = computed(() => this.filteredReports().find((item) => item.id === this.reportId()));
  readonly canUpload = computed(() => this.auth.hasAnyRole('technical_director', 'coach', 'analyst'));
  readonly canDelete = computed(() => this.auth.hasAnyRole('technical_director'));
  readonly canReview = computed(() => this.auth.hasAnyRole('technical_director', 'coach'));
  readonly isStaff = computed(() => this.auth.hasAnyRole('admin', 'technical_director', 'coach', 'analyst', 'medical'));
  readonly hasRunningJob = computed(() => this.jobs().some(running));
  readonly jobLabels = JOB_STATUS;
  private readonly reportReload = signal(0);
  private readonly reportsQuery = computed(() => ({ id: this.scopeId(), refresh: this.reportReload() }));
  private readonly watchJob = computed(() => this.jobs().find(running)?.id ?? '');

  title = '';
  identifiedPlayer = '';
  jersey: number | null = null;

  constructor() {
    this.destroyRef.onDestroy(() => { this.destroyed = true; this.cancelUpload(); });
    const focus = this.route.snapshot.queryParamMap;
    this.matchId.set(focus.get('matchId') ?? '');
    this.matchLabel.set(focus.get('matchLabel') ?? '');

    if (this.isStaff()) {
      this.teams.list().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: (teams) => {
          const selected = teams.find((team) => team.id === focus.get('teamId'));
          if (!selected) this.clearMatchFilter();
          this.scopeId.set(selected?.id ?? teams[0]?.id ?? '');
        },
        error: (error) => this.showError(error, 'Impossible de charger les équipes.'),
      });
    } else {
      this.playerApi.listAssigned().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: (players) => { this.players.set(players); this.scopeId.set(players[0]?.id ?? ''); },
        error: (error) => this.showError(error, 'Impossible de charger les joueurs.'),
      });
    }

    toObservable(this.scopeId).pipe(
      switchMap((teamId) => {
        if (!this.isStaff() || !teamId) return of([]);
        this.loading.set(true);
        return this.api.videos(teamId).pipe(
          catchError((error) => { this.showError(error, 'Impossible de charger les vidéos.'); return of([]); }),
          finalize(() => this.loading.set(false)),
        );
      }),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((videos) => this.videos.set(videos));

    toObservable(this.scopeId).pipe(
      switchMap((id) => this.canReview() && id ? this.playerApi.byTeam(id).pipe(
        catchError((error) => { this.showError(error, 'Impossible de charger les joueurs.'); return of([]); }),
      ) : of([])),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((players) => { if (this.isStaff()) this.players.set(players); });

    toObservable(this.reportsQuery).pipe(
      switchMap(({ id }) => {
        if (!id) return of([]);
        this.reportsLoading.set(true);
        const request = this.isStaff() ? this.api.teamReports(id) : this.api.playerReports(id);
        return request.pipe(
          catchError((error) => { this.showError(error, 'Impossible de charger les rapports.'); return of([]); }),
          finalize(() => this.reportsLoading.set(false)),
        );
      }),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((reports) => this.reports.set(reports));

    toObservable(this.videoId).pipe(
      switchMap((id) => {
        this.jobs.set([]);
        if (!id) return of([]);
        this.jobsLoading.set(true);
        return this.api.jobs(id).pipe(
          catchError((error) => { this.showError(error, 'Impossible de charger les analyses.'); return of([]); }),
          finalize(() => this.jobsLoading.set(false)),
        );
      }),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((jobs) => this.jobs.set(jobs));

    toObservable(this.watchJob).pipe(
      switchMap((id) => !id ? of(null) : timer(2000, 5000).pipe(
        exhaustMap(() => this.api.job(id).pipe(
          catchError((error) => { this.showError(error, 'Impossible d’actualiser l’analyse.'); return of(null); }),
        )),
        takeWhile((job) => !job || running(job), true),
      )),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((job) => {
      if (!job || job.videoId !== this.videoId()) return;
      this.jobs.update((jobs) => jobs.map((current) => current.id === job.id ? job : current));
      if (job.status === 'SUCCEEDED') this.refreshReports();
    });
  }

  changeScope(id: string): void {
    this.error.set('');
    this.videos.set([]);
    this.reports.set([]);
    this.selectVideo('');
    if (this.isStaff()) this.clearMatchFilter();
    this.scopeId.set(id);
  }

  clearMatchFilter(): void {
    this.matchId.set('');
    this.matchLabel.set('');
  }

  selectVideo(id: string): void {
    this.videoId.set(id === this.videoId() ? '' : id);
    this.reportId.set('');
    this.playback.set('');
  }

  selectReport(report: VideoReport): void {
    this.identifiedPlayer = report.stats.playerId;
    this.jersey = report.stats.jerseyNumber;
    this.reportId.set(report.id);
  }

  refreshReports(): void { this.reportReload.update((count) => count + 1); }

  async upload(input: HTMLInputElement): Promise<void> {
    const file = input.files?.[0];
    const teamId = this.scopeId();
    const title = this.title.trim();
    if (!file || !teamId || !title || this.progress() !== null) return;
    this.error.set('');
    const controller = new AbortController();
    this.uploadController = controller;
    this.progress.set(0);
    try {
      const result = await this.api.upload(
        { teamId, title, category: this.teams.get(teamId)?.category || 'Équipe', matchId: this.matchId() || undefined },
        file, controller.signal,
        (percent) => this.progress.set(percent),
      );
      if (this.destroyed) return;
      this.videos.update((items) => [result, ...items.filter((video) => video.id !== result.id)]);
      this.selectVideo(result.id);
      this.uploadOpen.set(false);
      this.title = '';
      this.hasFile.set(false);
      input.value = '';
    } catch (error) {
      if (!controller.signal.aborted && !this.destroyed) {
        this.showError(error, error instanceof Error ? error.message : 'Le téléversement a échoué.');
      }
    } finally {
      this.uploadController = undefined;
      this.progress.set(null);
    }
  }

  cancelUpload(): void { this.uploadController?.abort(); }

  play(id: string): void {
    this.commit(this.api.playback(id), ({ url }) => { if (this.videoId() === id) this.playback.set(url); });
  }

  analyze(id: string): void {
    this.commit(this.api.analyze(id), (job) => { if (this.videoId() === id) this.jobs.update((jobs) => [job, ...jobs]); });
  }

  deleteVideo(id: string): void {
    if (window.confirm('Supprimer cette vidéo ?')) this.commit(this.api.delete(id), () => {
      this.videos.update((videos) => videos.filter((video) => video.id !== id));
      if (this.videoId() === id) this.selectVideo('');
    });
  }

  exportReport(id: string): void {
    this.commit(this.api.export(id), (blob) => downloadFile(blob, `rapport-${id}.pdf`));
  }

  identify(report: VideoReport): void {
    const player = this.players().find((item) => item.id === this.identifiedPlayer);
    if (!player || this.jersey === null) return;
    this.commit(this.api.identify(report, player.id, `${player.firstName} ${player.lastName}`, this.jersey), (updated) => this.replaceReport(updated));
  }

  review(report: VideoReport): void {
    this.commit(this.api.review(report), (updated) => this.replaceReport(updated));
  }

  private replaceReport(report: VideoReport): void {
    this.reports.update((reports) => reports.map((current) => current.id === report.id ? report : current));
  }

  private commit<T>(request: Observable<T>, onSuccess: (value: T) => void): void {
    this.error.set('');
    this.busy.set(true);
    request.pipe(finalize(() => this.busy.set(false)), takeUntilDestroyed(this.destroyRef)).subscribe({
      next: onSuccess,
      error: (error) => this.showError(error, 'Impossible de terminer cette opération.'),
    });
  }

  private showError(error: unknown, fallback: string): void { this.error.set(requestError(error, fallback)); }
}
