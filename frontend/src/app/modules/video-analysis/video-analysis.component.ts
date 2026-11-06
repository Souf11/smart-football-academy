import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { VideoAnalysisService } from '../../core/services/video-analysis.service';
import { PageHeaderComponent } from '../../shared/ui/page-header/page-header.component';
import { IconComponent } from '../../shared/ui/icon/icon.component';
import { HeatmapPitchComponent } from '../../shared/ui/heatmap-pitch/heatmap-pitch.component';
import { StatusPillComponent } from '../../shared/ui/status-pill/status-pill.component';

@Component({
  selector: 'sfa-video-analysis',
  standalone: true,
  imports: [CommonModule, PageHeaderComponent, IconComponent, HeatmapPitchComponent, StatusPillComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sfa-page-header eyebrow="Statistiques, cartes de chaleur et rapports" title="Analyse vidéo IA">
      <button type="button" (click)="fileInput.click()" class="btn-primary">
        <sfa-icon name="upload-cloud" [size]="16" />
        Importer une vidéo
      </button>
    </sfa-page-header>

    <input #fileInput type="file" accept="video/*" class="hidden" (change)="onFileSelected($event)" />

    <div class="grid grid-cols-1 gap-6 xl:grid-cols-2">
      <div class="flex flex-col gap-6">
        <div
          class="card flex flex-col items-center justify-center border-2 border-dashed py-12 text-center transition"
          [class]="dragging() ? 'border-pitch bg-pitch-50' : 'border-night-900/15'"
          (dragover)="onDragOver($event)"
          (dragleave)="dragging.set(false)"
          (drop)="onDrop($event)"
        >
          @if (video.uploading()) {
            <div class="flex h-14 w-14 items-center justify-center rounded-2xl bg-pitch-50">
              <sfa-icon name="upload-cloud" [size]="26" class="text-pitch" />
            </div>
            <p class="mt-4 font-semibold text-night-900">Envoi en cours… {{ video.uploadProgress() }} %</p>
            <div class="mt-3 h-2 w-full max-w-xs overflow-hidden rounded-full bg-night-900/8">
              <div class="h-full rounded-full bg-pitch transition-all" [style.width.%]="video.uploadProgress()"></div>
            </div>
          } @else {
            <div class="flex h-14 w-14 items-center justify-center rounded-2xl bg-mist">
              <sfa-icon name="video" [size]="24" class="text-night-900/50" />
            </div>
            <p class="mt-4 font-semibold text-night-900">Glissez la vidéo du match ici</p>
            <p class="mx-auto mt-2 max-w-sm text-sm text-night-900/50">
              Une vidéo en 1080p donne les meilleurs résultats. Le traitement tourne en arrière-plan, vous pouvez
              quitter la page.
            </p>
            <button type="button" (click)="fileInput.click()" class="btn-secondary mt-5">Choisir un fichier</button>
          }
        </div>

        <div class="card">
          <div class="mb-4 flex flex-wrap items-center justify-between gap-2">
            <div>
              <h2 class="font-display text-xl font-bold uppercase tracking-wide text-night-900">Traitement en cours</h2>
              <p class="text-sm text-night-900/50">{{ video.job().matchLabel }} · étape {{ video.job().currentStepIndex + 1 }} sur {{ video.job().steps.length }}</p>
            </div>
            @if (video.job().needsCoachValidation) {
              <span class="pill bg-amber-50 text-amber-700">
                <sfa-icon name="alert-circle" [size]="12" />
                Validation du coach requise
              </span>
            }
          </div>

          <div class="flex flex-col divide-y divide-night-900/6">
            @for (step of video.job().steps; track step.order) {
              <div class="flex items-center justify-between gap-3 py-3">
                <div class="flex items-center gap-3">
                  @if (step.status === 'done') {
                    <span class="flex h-7 w-7 items-center justify-center rounded-full bg-pitch text-white">
                      <sfa-icon name="check" [size]="13" [strokeWidth]="2.6" />
                    </span>
                  } @else if (step.status === 'active') {
                    <span class="flex h-7 w-7 items-center justify-center rounded-full bg-amber-600 text-xs font-bold text-night-900">
                      {{ step.order }}
                    </span>
                  } @else {
                    <span class="flex h-7 w-7 items-center justify-center rounded-full bg-night-900/8 text-xs font-bold text-night-900/40">
                      {{ step.order }}
                    </span>
                  }
                  <p class="font-medium" [class]="step.status === 'upcoming' ? 'text-night-900/40' : 'text-night-900'">{{ step.label }}</p>
                </div>

                @if (step.status === 'active') {
                  <button type="button" (click)="video.validateCurrentStep()" class="rounded-lg border border-pitch px-3 py-1.5 text-xs font-semibold text-pitch hover:bg-pitch-50">
                    Valider
                  </button>
                } @else {
                  <span class="text-xs text-night-900/35">{{ step.status === 'done' ? 'Terminé' : 'À venir' }}</span>
                }
              </div>
            }
          </div>
        </div>
      </div>

      <div class="card">
        <div class="mb-4 flex items-start justify-between gap-3">
          <div>
            <h2 class="font-display text-xl font-bold uppercase tracking-wide text-night-900">Dernier rapport</h2>
            <p class="text-sm text-night-900/50">{{ video.report().category }} · {{ video.report().matchLabel }} · {{ video.report().dateLabel }}</p>
          </div>
          @if (video.report().reviewedByCoach) {
            <sfa-status-pill label="Relu par le coach" tone="success" icon="check" />
          }
        </div>

        <sfa-heatmap-pitch [zones]="video.report().heatZones" />

        <div class="mt-4 flex items-center justify-between">
          <p class="font-semibold text-night-900">
            Joueur n° {{ video.report().stats.jerseyNumber }} · {{ video.report().stats.playerName }}
          </p>
          <button type="button" (click)="video.cyclePlayer()" class="btn-secondary px-4 py-2 text-xs">Changer de joueur</button>
        </div>

        <p class="mb-2 mt-5 text-xs font-bold uppercase tracking-wide text-night-900/45">Physiques</p>
        <div class="grid grid-cols-3 gap-3">
          <div class="rounded-xl bg-mist p-3.5">
            <p class="font-display text-2xl font-bold text-night-900">{{ video.report().stats.distanceKm }} km</p>
            <p class="text-xs text-night-900/50">Distance</p>
          </div>
          <div class="rounded-xl bg-mist p-3.5">
            <p class="font-display text-2xl font-bold text-night-900">{{ video.report().stats.sprints }}</p>
            <p class="text-xs text-night-900/50">Sprints</p>
          </div>
          <div class="rounded-xl bg-mist p-3.5">
            <p class="font-display text-2xl font-bold text-night-900">{{ video.report().stats.topSpeedKmh }} km/h</p>
            <p class="text-xs text-night-900/50">Vitesse max</p>
          </div>
        </div>

        <p class="mb-2 mt-5 text-xs font-bold uppercase tracking-wide text-night-900/45">Techniques et collectifs</p>
        <div class="grid grid-cols-3 gap-3">
          <div class="rounded-xl bg-mist p-3.5">
            <p class="font-display text-2xl font-bold text-night-900">{{ video.report().stats.passes }}</p>
            <p class="text-xs text-night-900/50">Passes</p>
          </div>
          <div class="rounded-xl bg-mist p-3.5">
            <p class="font-display text-2xl font-bold text-night-900">{{ video.report().stats.shots }}</p>
            <p class="text-xs text-night-900/50">Tirs</p>
          </div>
          <div class="rounded-xl bg-mist p-3.5">
            <p class="font-display text-2xl font-bold text-night-900">{{ video.report().stats.teamPossessionPct }} %</p>
            <p class="text-xs text-night-900/50">Possession équipe</p>
          </div>
        </div>

        <div class="mt-5 rounded-xl bg-mist p-4 text-sm text-night-900/65">
          <strong class="text-night-900">Résumé rédigé par l'IA.</strong>
          {{ video.report().aiSummary }}
        </div>

        <div class="mt-5 flex gap-3">
          <button type="button" class="btn-secondary flex-1">Exporter en PDF</button>
          <button type="button" class="btn-primary flex-1">Partager aux familles</button>
        </div>
      </div>
    </div>
  `,
})
export class VideoAnalysisComponent {
  readonly video = inject(VideoAnalysisService);
  readonly dragging = signal(false);

  onDragOver(event: DragEvent): void {
    event.preventDefault();
    this.dragging.set(true);
  }

  onDrop(event: DragEvent): void {
    event.preventDefault();
    this.dragging.set(false);
    const file = event.dataTransfer?.files?.[0];
    if (file) {
      this.video.simulateUpload(file.name);
    }
  }

  onFileSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (file) {
      this.video.simulateUpload(file.name);
    }
    input.value = '';
  }
}
