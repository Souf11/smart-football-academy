import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { Observable, catchError, exhaustMap, finalize, of, switchMap, takeWhile, timer } from 'rxjs';
import { downloadFile, requestError } from '../../core/api/feature-api';
import { Player } from '../../core/models/player.model';
import { PitchCalibration, PlayerTrack, VideoAsset, VideoJob, VideoReport } from '../../core/models/video-analysis.model';
import { AuthService } from '../../core/services/auth.service';
import { PlayerService } from '../../core/services/player.service';
import { TeamService } from '../../core/services/team.service';
import { VideoAnalysisService } from '../../core/services/video-analysis.service';
import { PageHeaderComponent } from '../../shared/ui/page-header/page-header.component';
import { PitchCalibratorComponent } from './pitch-calibrator.component';
import { Identity, PlayerReportComponent } from './player-report.component';
import { TrackedVideoComponent } from './tracked-video.component';
import { formatNumber } from './format-number';

const running = (job: VideoJob) => job.status === 'QUEUED' || job.status === 'DISPATCHED';
type Group = 'ALL' | 'A' | 'B' | 'OTHER';

@Component({
  selector: 'sfa-video-analysis',
  standalone: true,
  imports: [DatePipe, FormsModule, PageHeaderComponent, PitchCalibratorComponent, PlayerReportComponent, TrackedVideoComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sfa-page-header title="Analyse vidéo">
      @if (canUpload()) {
        <button type="button" class="btn-primary" [disabled]="!scopeId() || progress() !== null" (click)="uploadOpen() ? closeUpload() : uploadOpen.set(true)">
          {{ uploadOpen() ? 'Fermer' : 'Importer une vidéo' }}
        </button>
      }
    </sfa-page-header>

    @if (error()) { <p class="mb-4 rounded-xl bg-rose-50 px-4 py-3 text-sm text-rose-700" role="alert">{{ error() }}</p> }
    @if (matchId()) {
      <div class="mb-4 flex flex-wrap items-center gap-3 text-sm">
        <span>{{ matchLabel() || 'Match sélectionné' }}</span>
        <button class="btn-secondary !py-2" type="button" [disabled]="progress() !== null" (click)="clearMatchFilter()">Afficher toutes les vidéos</button>
      </div>
    }

    @if (uploadOpen()) {
      <form class="card mb-6" #uploadForm="ngForm" (ngSubmit)="upload()">
        <div class="grid gap-3 sm:grid-cols-2">
          <label class="text-sm font-semibold">Fichier vidéo
            <input class="input-field mt-1" type="file" accept="video/mp4,video/webm,video/quicktime,.mp4,.webm,.mov" (change)="chooseFile($any($event.target).files?.[0])" [disabled]="progress() !== null" />
          </label>
          <label class="text-sm font-semibold">Titre
            <input class="input-field mt-1" name="title" [(ngModel)]="title" maxlength="200" required [disabled]="progress() !== null" />
          </label>
        </div>
        <p class="mt-2 text-sm text-night-900/70">Filmez depuis un point fixe et en hauteur, avec le plus de terrain possible. MP4, WebM ou MOV.</p>
        @if (progress() !== null) {
          <div class="mt-4 flex flex-wrap items-center gap-3">
            <progress class="h-2 w-full max-w-96 accent-pitch" [value]="progress()" max="100" aria-label="Téléversement"></progress>
            <span class="text-sm tabular-nums" role="status">{{ progress() }} %</span>
            <button class="btn-secondary !py-2" type="button" (click)="cancelUpload()">Interrompre</button>
          </div>
        } @else if (localUrl()) {
          <h2 class="mb-2 mt-6 font-display text-xl font-bold">Repérer le terrain</h2>
          <sfa-pitch-calibrator [src]="localUrl()" (calibrationChange)="draft.set($event)" />
          <div class="mt-5 flex flex-wrap items-center gap-3">
            <button class="btn-primary" type="submit" [disabled]="uploadForm.invalid || !draft()">Lancer l’analyse</button>
            <button class="btn-ghost" type="button" [disabled]="uploadForm.invalid" (click)="upload(false)">Continuer sans mesurer les distances</button>
          </div>
        }
      </form>
    }

    @if (isStaff()) {
      <div class="grid items-start gap-6 lg:grid-cols-[15rem_minmax(0,1fr)]">
        <nav aria-label="Vidéos">
          <label class="block text-sm font-semibold">Équipe
            <select class="input-field mt-1 !py-2" [ngModel]="scopeId()" (ngModelChange)="changeScope($event)" [disabled]="progress() !== null">
              <option value="" disabled>Choisir une équipe</option>
              @for (team of teams.teams(); track team.id) { <option [value]="team.id">{{ team.name }}</option> }
            </select>
          </label>
          @if (loading()) { <p class="mt-4 text-sm text-night-900/70" role="status">Chargement des vidéos…</p> }
          @else {
            <ul class="mt-4 grid gap-1">
              @for (video of filteredVideos(); track video.id) {
                <li><button type="button" class="w-full rounded-xl px-3 py-2.5 text-left transition-colors hover:bg-white" [class.bg-white]="videoId() === video.id" [class.shadow-card]="videoId() === video.id"
                  [attr.aria-current]="videoId() === video.id" (click)="selectVideo(video.id)">
                  <span class="block break-words text-sm font-semibold">{{ video.title }}</span>
                  <span class="text-xs text-night-900/70">{{ video.createdAt | date:'dd/MM/yyyy' }}</span>
                </button></li>
              }
            </ul>
          }
        </nav>

        @if (selectedVideo(); as video) {
          <div class="min-w-0">
            <section class="rounded-2xl bg-white shadow-card">
              @if (calibrating()) {
                <div class="p-5">
                  <h2 class="mb-2 font-display text-2xl font-bold">Repérer le terrain</h2>
                  @if (playback(); as url) { <sfa-pitch-calibrator [src]="url" [initial]="video.calibration ?? null" (calibrationChange)="draft.set($event)" /> }
                  <div class="mt-5 flex flex-wrap gap-3">
                    <button type="button" class="btn-primary" [disabled]="!draft() || busy() || hasRunningJob()" (click)="saveCalibration(video.id)">Enregistrer et analyser</button>
                    <button type="button" class="btn-ghost" (click)="calibrating.set(false)">Annuler</button>
                  </div>
                </div>
              } @else {
                @if (playback(); as url) {
                  <sfa-tracked-video [src]="url" [tracks]="tracks()" [reports]="runReports()" [selectedId]="reportId()" (playerSelect)="selectReport($event)" />
                } @else { <div class="flex h-64 items-center justify-center rounded-t-2xl bg-night-900 text-sm text-white/80" role="status">Chargement de la vidéo…</div> }
                <div class="flex flex-wrap items-center justify-between gap-3 border-t border-night-900/10 px-4 py-3">
                  <h2 class="font-display text-xl font-bold">{{ video.title }}</h2>
                  <div class="flex flex-wrap gap-2">
                    @if (canUpload()) {
                      <button type="button" class="btn-secondary !px-4 !py-2" (click)="calibrating.set(true)" [disabled]="busy() || hasRunningJob() || !playback()">{{ video.calibration ? 'Ajuster le terrain' : 'Repérer le terrain' }}</button>
                      <button type="button" class="btn-secondary !px-4 !py-2" (click)="analyze(video.id)" [disabled]="busy() || jobsLoading() || hasRunningJob()">Relancer l’analyse</button>
                    }
                    @if (canDelete()) { <button type="button" class="btn-secondary !px-4 !py-2 !text-rose-700" (click)="deleteVideo(video.id)" [disabled]="busy()">Supprimer</button> }
                  </div>
                </div>
              }
            </section>

            @if (hasRunningJob()) {
              <div class="mt-4 flex items-center gap-3 rounded-xl bg-pitch-50 px-4 py-3 text-sm" role="status">
                <span class="h-4 w-4 shrink-0 animate-spin rounded-full border-2 border-pitch border-t-transparent motion-reduce:animate-none"></span>
                Analyse en cours. Elle peut durer plus longtemps que la vidéo ; vous pouvez quitter cette page.
              </div>
            } @else if (failedJob()) {
              <p class="mt-4 rounded-xl bg-rose-50 px-4 py-3 text-sm text-rose-700" role="alert">L’analyse a échoué. {{ failedJob()?.error }}</p>
            }

            @if (runReports().length && !calibrating()) {
              <div class="mt-6 grid items-start gap-6 xl:grid-cols-[minmax(0,1fr)_24rem]">
                <section class="min-w-0">
                  <div class="mb-3 flex flex-wrap items-center justify-between gap-3">
                    <h2 class="font-display text-2xl font-bold">{{ runReports().length }} joueurs suivis</h2>
                    @if (runs().length > 1) {
                      <label class="flex items-center gap-2 text-sm">Analyse du
                        <select class="input-field !w-auto !py-1.5" [ngModel]="jobId()" (ngModelChange)="chosenJob.set($event); reportId.set('')">
                          @for (run of runs(); track run.jobId) { <option [value]="run.jobId">{{ run.completedAt | date:'dd/MM/yyyy HH:mm' }}</option> }
                        </select>
                      </label>
                    }
                  </div>
                  @if (coverage(); as text) { <p class="mb-3 rounded-xl bg-amber-50 px-4 py-3 text-sm">{{ text }}</p> }
                  @if (groups().length > 1) {
                    <div class="mb-3 flex flex-wrap gap-2" role="group" aria-label="Filtrer par équipe">
                      @for (item of groups(); track item.id) {
                        <button type="button" class="flex items-center gap-2 rounded-full border px-3 py-1.5 text-sm font-semibold" [attr.aria-pressed]="group() === item.id"
                          [class.border-pitch]="group() === item.id" [class.bg-pitch-50]="group() === item.id" [class.border-transparent]="group() !== item.id" (click)="group.set(item.id)">
                          @if (item.colour) { <span class="h-3 w-3 rounded-full border border-night-900/30" [style.background]="item.colour"></span> }
                          {{ item.label }} <span class="tabular-nums text-night-900/70">{{ item.count }}</span>
                        </button>
                      }
                    </div>
                  }
                  <ul class="divide-y divide-night-900/10 overflow-hidden rounded-2xl bg-white shadow-card">
                    @for (report of visibleReports(); track report.id) {
                      <li><button type="button" class="flex w-full items-center gap-3 px-3 py-2 text-left hover:bg-mist" [class.bg-amber-50]="reportId() === report.id" [attr.aria-pressed]="reportId() === report.id" (click)="selectReport(report.id)">
                        @if (report.stats.thumbnail) { <img class="h-12 w-12 shrink-0 rounded-lg object-cover" [src]="'data:image/jpeg;base64,' + report.stats.thumbnail" alt="" /> }
                        <span class="min-w-0 flex-1">
                          <span class="block truncate text-sm font-semibold">{{ report.stats.playerName }}</span>
                          <span class="text-xs" [class.text-[#8a5200]]="!report.identificationValidated" [class.text-night-900]="report.identificationValidated">{{ report.reviewedByCoach ? 'Publié' : report.identificationValidated ? 'Prêt à publier' : 'À identifier' }}</span>
                        </span>
                        @if (report.stats.distanceKm !== null) {
                          <span class="shrink-0 text-right text-sm tabular-nums">
                            <span class="block font-semibold">{{ format(report.stats.distanceKm * 1000) }} m</span>
                            <span class="text-xs text-night-900/70">{{ format(report.stats.topSpeedKmh, 1) }} km/h max</span>
                          </span>
                        } @else { <span class="shrink-0 text-xs text-night-900/70">{{ format(report.stats.observedSeconds) }} s suivies</span> }
                      </button></li>
                    }
                  </ul>
                </section>
                <aside class="rounded-2xl bg-white p-5 shadow-card xl:sticky xl:top-4" aria-label="Rapport du joueur">
                  @if (selectedReport(); as report) {
                    <sfa-player-report [report]="report" [players]="players()" [taken]="taken()" [canReview]="canReview()" [canCalibrate]="canUpload()" [busy]="busy()"
                      (identify)="identify(report, $event)" (publish)="review($event)" (export)="exportReport($event.id)" (calibrate)="calibrating.set(true)" />
                  } @else { <p class="text-sm text-night-900/70">Sélectionnez un joueur dans la vidéo ou dans la liste pour voir ses mesures et l’identifier.</p> }
                </aside>
              </div>
            } @else if (!calibrating() && !hasRunningJob() && !reportsLoading() && !jobsLoading() && !failedJob()) {
              <p class="mt-4 text-sm text-night-900/70">Aucun résultat pour cette vidéo. Lancez une analyse pour suivre les joueurs.</p>
            }
          </div>
        } @else if (!loading()) {
          <div class="card">
            <h2 class="font-display text-2xl font-bold">Aucune vidéo pour cette équipe</h2>
            <p class="mt-1 max-w-prose text-sm text-night-900/75">Importez un match ou un entraînement : chaque joueur visible sera suivi, puis vous indiquerez qui il est.</p>
          </div>
        }
      </div>
    } @else {
      <div class="grid items-start gap-6 lg:grid-cols-[15rem_minmax(0,40rem)]">
        <nav aria-label="Rapports">
          <label class="block text-sm font-semibold">Joueur
            <select class="input-field mt-1 !py-2" [ngModel]="scopeId()" (ngModelChange)="changeScope($event)">
              <option value="" disabled>Choisir un joueur</option>
              @for (player of players(); track player.id) { <option [value]="player.id">{{ player.firstName }} {{ player.lastName }}</option> }
            </select>
          </label>
          <ul class="mt-4 grid gap-1">
            @for (report of reports(); track report.id) {
              <li><button type="button" class="w-full rounded-xl px-3 py-2.5 text-left hover:bg-white" [class.bg-white]="selectedReport()?.id === report.id" [attr.aria-current]="selectedReport()?.id === report.id" (click)="selectReport(report.id)">
                <span class="block text-sm font-semibold">{{ report.matchLabel }}</span><span class="text-xs text-night-900/70">{{ report.completedAt | date:'dd/MM/yyyy' }}</span>
              </button></li>
            }
          </ul>
        </nav>
        <section class="card">
          @if (selectedReport(); as report) { <sfa-player-report [report]="report" [busy]="busy()" (export)="exportReport($event.id)" /> }
          @else { <p class="text-sm text-night-900/70">{{ reportsLoading() ? 'Chargement…' : 'Aucun rapport publié pour le moment. Il apparaîtra ici dès que le coach l’aura validé.' }}</p> }
        </section>
      </div>
    }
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
  readonly localUrl = signal('');
  readonly draft = signal<PitchCalibration | null>(null);
  readonly calibrating = signal(false);
  readonly tracks = signal<PlayerTrack[]>([]);
  readonly group = signal<Group>('ALL');
  readonly chosenJob = signal('');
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
  readonly format = formatNumber;
  readonly runs = computed(() => {
    const seen = new Map<string, VideoReport>();
    this.reports().filter((item) => item.videoId === this.videoId()).forEach((item) => seen.set(item.jobId, seen.get(item.jobId) ?? item));
    return [...seen.values()].sort((a, b) => b.completedAt.localeCompare(a.completedAt));
  });
  readonly jobId = computed(() => this.runs().find((run) => run.jobId === this.chosenJob())?.jobId ?? this.runs()[0]?.jobId ?? '');
  readonly runReports = computed(() => this.reports().filter((item) => !!this.jobId() && item.jobId === this.jobId())
    .sort((a, b) => (b.stats.observedSeconds ?? 0) - (a.stats.observedSeconds ?? 0) || a.stats.playerName.localeCompare(b.stats.playerName, 'fr', { numeric: true })));
  readonly groups = computed(() => {
    const of = (id: Group) => this.runReports().filter((item) => id === 'ALL' || (item.stats.teamGroup ?? 'OTHER') === id);
    const labels: [Group, string][] = [['ALL', 'Tous'], ['A', 'Équipe A'], ['B', 'Équipe B'], ['OTHER', 'Gardiens et autres']];
    if (!of('A').length) return [];
    return labels.map(([id, label]) => ({
      id, label, count: of(id).length, colour: id === 'A' || id === 'B' ? of(id)[0]?.stats.shirtColour ?? '' : '',
    })).filter((item) => item.count);
  });
  readonly visibleReports = computed(() => this.runReports().filter((item) => this.group() === 'ALL' || (item.stats.teamGroup ?? 'OTHER') === this.group()));
  readonly selectedReport = computed(() => this.isStaff()
    ? this.runReports().find((item) => item.id === this.reportId())
    : this.reports().find((item) => item.id === this.reportId()) ?? this.reports()[0]);
  readonly taken = computed<ReadonlySet<string>>(() => new Set(this.runReports().filter((item) => item.identificationValidated).map((item) => item.stats.playerId)));
  readonly coverage = computed(() => {
    const { analysedSeconds, videoSeconds } = this.runReports()[0] ?? {};
    if (!analysedSeconds || !videoSeconds || videoSeconds - analysedSeconds < 5) return '';
    return `Seules les ${Math.round(analysedSeconds / 60)} premières minutes sur ${Math.round(videoSeconds / 60)} ont été analysées. Importez la suite séparément pour la mesurer.`;
  });
  readonly canUpload = computed(() => this.auth.hasAnyRole('technical_director', 'coach', 'analyst'));
  readonly canDelete = computed(() => this.auth.hasAnyRole('technical_director'));
  readonly canReview = computed(() => this.auth.hasAnyRole('technical_director', 'coach'));
  readonly isStaff = computed(() => this.auth.hasAnyRole('admin', 'technical_director', 'coach', 'analyst', 'medical'));
  readonly failedJob = computed(() => this.jobs().slice(0, 1).find((job) => job.status === 'FAILED'));
  readonly hasRunningJob = computed(() => this.jobs().some(running));
  private readonly reportReload = signal(0);
  private readonly reportsQuery = computed(() => ({ id: this.scopeId(), refresh: this.reportReload() }));
  private readonly watchJob = computed(() => this.jobs().find(running)?.id ?? '');

  title = '';
  private file: File | null = null;

  constructor() {
    this.destroyRef.onDestroy(() => { this.destroyed = true; this.cancelUpload(); this.releaseFile(); });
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
    ).subscribe((videos) => {
      this.videos.set(videos);
      if (!this.filteredVideos().some((video) => video.id === this.videoId())) this.selectVideo(this.filteredVideos()[0]?.id ?? '');
    });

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

    toObservable(this.videoId).pipe(
      switchMap((id) => !id ? of(null) : this.api.playback(id).pipe(
        catchError((error) => { this.showError(error, 'Impossible de lire la vidéo.'); return of(null); }),
      )),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((access) => this.playback.set(access?.url ?? ''));

    toObservable(this.jobId).pipe(
      switchMap((id) => {
        this.tracks.set([]);
        return !id || !this.isStaff() ? of([]) : this.api.tracks(id).pipe(
          catchError((error) => { this.showError(error, 'Impossible d’afficher les joueurs sur la vidéo.'); return of([]); }),
        );
      }),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((tracks) => this.tracks.set(tracks));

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
      if (job.status === 'SUCCEEDED') { this.chosenJob.set(''); this.reportId.set(''); this.refreshReports(); }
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
    if (id === this.videoId()) return;
    this.videoId.set(id);
    this.calibrating.set(false);
    this.group.set('ALL');
    this.chosenJob.set('');
    this.reportId.set('');
    this.playback.set('');
  }

  selectReport(id: string): void { this.reportId.set(id); }

  refreshReports(): void { this.reportReload.update((count) => count + 1); }

  chooseFile(file: File | undefined): void {
    this.releaseFile();
    if (!file) return;
    this.file = file;
    this.localUrl.set(URL.createObjectURL(file));
    if (!this.title.trim()) this.title = file.name.replace(/\.[^.]+$/, '').slice(0, 200);
  }

  closeUpload(): void {
    this.uploadOpen.set(false);
    this.title = '';
    this.releaseFile();
  }

  private releaseFile(): void {
    if (this.localUrl()) URL.revokeObjectURL(this.localUrl());
    this.localUrl.set('');
    this.draft.set(null);
    this.file = null;
  }

  async upload(withPitch = true): Promise<void> {
    const file = this.file;
    const teamId = this.scopeId();
    const title = this.title.trim();
    const calibration = withPitch ? this.draft() : null;
    if (!file || !teamId || !title || (withPitch && !calibration) || this.progress() !== null) return;
    this.error.set('');
    const controller = new AbortController();
    this.uploadController = controller;
    this.progress.set(0);
    try {
      const result = await this.api.upload(
        { teamId, title, category: this.teams.get(teamId)?.category || 'Équipe', matchId: this.matchId() || undefined, calibration },
        file, controller.signal,
        (percent) => this.progress.set(percent),
      );
      if (this.destroyed) return;
      this.videos.update((items) => [result, ...items.filter((video) => video.id !== result.id)]);
      this.selectVideo(result.id);
      this.closeUpload();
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

  saveCalibration(id: string): void {
    const calibration = this.draft();
    if (!calibration) return;
    this.commit(this.api.calibrate(id, calibration).pipe(switchMap((video) => {
      this.videos.update((videos) => videos.map((item) => item.id === id ? video : item));
      return this.api.analyze(id);
    })), (job) => {
      this.calibrating.set(false);
      if (this.videoId() === id) this.jobs.update((jobs) => [job, ...jobs]);
    });
  }

  analyze(id: string): void {
    this.commit(this.api.analyze(id), (job) => { if (this.videoId() === id) this.jobs.update((jobs) => [job, ...jobs]); });
  }

  deleteVideo(id: string): void {
    if (window.confirm('Supprimer cette vidéo ?')) this.commit(this.api.delete(id), () => {
      this.videos.update((videos) => videos.filter((video) => video.id !== id));
      if (this.videoId() === id) this.selectVideo(this.filteredVideos()[0]?.id ?? '');
    });
  }

  exportReport(id: string): void {
    this.commit(this.api.export(id), (blob) => downloadFile(blob, `rapport-${id}.pdf`));
  }

  identify(report: VideoReport, { player, jersey }: Identity): void {
    this.commit(this.api.identify(report, player.id, `${player.firstName} ${player.lastName}`, jersey), (updated) => this.replaceReport(updated));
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
