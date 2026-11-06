import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import {
  IonBackButton,
  IonButtons,
  IonContent,
  IonHeader,
  IonIcon,
  IonTitle,
  IonToolbar,
} from '@ionic/angular/standalone';
import { VideoAnalysisService } from '../../core/services/video-analysis.service';
import { HeatmapPitchComponent } from '../../shared/ui/heatmap-pitch/heatmap-pitch.component';

@Component({
  selector: 'sfa-video-analysis',
  standalone: true,
  imports: [CommonModule, IonHeader, IonToolbar, IonTitle, IonButtons, IonBackButton, IonContent, IonIcon, HeatmapPitchComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ion-header class="ion-no-border">
      <ion-toolbar color="light">
        <ion-buttons slot="start">
          <ion-back-button defaultHref="/tabs/plus" text=""></ion-back-button>
        </ion-buttons>
        <ion-title class="font-display text-xl font-bold uppercase">Analyse vidéo</ion-title>
      </ion-toolbar>
    </ion-header>

    <ion-content [fullscreen]="true">
      <input #fileInput type="file" accept="video/*" class="hidden" (change)="onFileSelected($event)" />

      <div class="flex flex-col gap-4 px-4 py-4">
        <div class="card flex flex-col items-center border-2 border-dashed border-night-900/15 py-8 text-center">
          @if (video.uploading()) {
            <div class="flex h-12 w-12 items-center justify-center rounded-2xl bg-pitch-50">
              <ion-icon name="cloud-upload-outline" class="text-xl text-pitch" />
            </div>
            <p class="mt-3 font-semibold text-night-900">Envoi en cours… {{ video.uploadProgress() }} %</p>
            <div class="mt-3 h-2 w-full max-w-xs overflow-hidden rounded-full bg-night-900/8">
              <div class="h-full rounded-full bg-pitch transition-all" [style.width.%]="video.uploadProgress()"></div>
            </div>
          } @else {
            <div class="flex h-12 w-12 items-center justify-center rounded-2xl bg-mist">
              <ion-icon name="videocam-outline" class="text-xl text-night-900/50" />
            </div>
            <p class="mt-3 font-semibold text-night-900">Importer la vidéo du match</p>
            <p class="mx-auto mt-1.5 max-w-xs text-sm text-night-900/50">Le traitement tourne en arrière-plan.</p>
            <button type="button" (click)="fileInput.click()" class="btn-secondary mt-4">Choisir un fichier</button>
          }
        </div>

        <div class="card">
          <div class="mb-3 flex items-start justify-between gap-2">
            <div>
              <h2 class="font-display text-lg font-bold uppercase tracking-wide text-night-900">Traitement</h2>
              <p class="text-xs text-night-900/50">étape {{ video.job().currentStepIndex + 1 }} sur {{ video.job().steps.length }}</p>
            </div>
            @if (video.job().needsCoachValidation) {
              <span class="pill shrink-0 bg-amber-50 text-amber-700">
                <ion-icon name="alert-circle-outline" class="text-xs" />
                À valider
              </span>
            }
          </div>

          <div class="flex flex-col divide-y divide-night-900/6">
            @for (step of video.job().steps; track step.order) {
              <div class="flex items-center justify-between gap-2 py-2.5">
                <div class="flex min-w-0 items-center gap-2.5">
                  @if (step.status === 'done') {
                    <span class="flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-pitch text-white">
                      <ion-icon name="checkmark-outline" class="text-xs" />
                    </span>
                  } @else if (step.status === 'active') {
                    <span class="flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-amber-600 text-[11px] font-bold text-night-900">
                      {{ step.order }}
                    </span>
                  } @else {
                    <span class="flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-night-900/8 text-[11px] font-bold text-night-900/40">
                      {{ step.order }}
                    </span>
                  }
                  <p class="truncate text-sm font-medium" [class]="step.status === 'upcoming' ? 'text-night-900/40' : 'text-night-900'">{{ step.label }}</p>
                </div>
                @if (step.status === 'active') {
                  <button type="button" (click)="video.validateCurrentStep()" class="shrink-0 rounded-lg border border-pitch px-2.5 py-1 text-xs font-semibold text-pitch">
                    Valider
                  </button>
                }
              </div>
            }
          </div>
        </div>

        <div class="card">
          <div class="mb-3 flex items-start justify-between gap-2">
            <div>
              <h2 class="font-display text-lg font-bold uppercase tracking-wide text-night-900">Dernier rapport</h2>
              <p class="text-xs text-night-900/50">{{ video.report().matchLabel }} · {{ video.report().dateLabel }}</p>
            </div>
            @if (video.report().reviewedByCoach) {
              <span class="pill shrink-0 bg-pitch-50 text-pitch-700">
                <ion-icon name="checkmark-outline" class="text-xs" />
                Relu
              </span>
            }
          </div>

          <sfa-heatmap-pitch [zones]="video.report().heatZones" />

          <div class="mt-3 flex items-center justify-between gap-2">
            <p class="truncate text-sm font-semibold text-night-900">
              N° {{ video.report().stats.jerseyNumber }} · {{ video.report().stats.playerName }}
            </p>
            <button type="button" (click)="video.cyclePlayer()" class="btn-secondary shrink-0 px-3 py-1.5 text-xs">Changer</button>
          </div>

          <div class="mt-4 grid grid-cols-3 gap-2">
            <div class="rounded-xl bg-mist p-2.5 text-center">
              <p class="font-display text-lg font-bold text-night-900">{{ video.report().stats.distanceKm }}</p>
              <p class="text-[10px] text-night-900/50">km</p>
            </div>
            <div class="rounded-xl bg-mist p-2.5 text-center">
              <p class="font-display text-lg font-bold text-night-900">{{ video.report().stats.sprints }}</p>
              <p class="text-[10px] text-night-900/50">sprints</p>
            </div>
            <div class="rounded-xl bg-mist p-2.5 text-center">
              <p class="font-display text-lg font-bold text-night-900">{{ video.report().stats.topSpeedKmh }}</p>
              <p class="text-[10px] text-night-900/50">km/h max</p>
            </div>
            <div class="rounded-xl bg-mist p-2.5 text-center">
              <p class="font-display text-lg font-bold text-night-900">{{ video.report().stats.passes }}</p>
              <p class="text-[10px] text-night-900/50">passes</p>
            </div>
            <div class="rounded-xl bg-mist p-2.5 text-center">
              <p class="font-display text-lg font-bold text-night-900">{{ video.report().stats.shots }}</p>
              <p class="text-[10px] text-night-900/50">tirs</p>
            </div>
            <div class="rounded-xl bg-mist p-2.5 text-center">
              <p class="font-display text-lg font-bold text-night-900">{{ video.report().stats.teamPossessionPct }}%</p>
              <p class="text-[10px] text-night-900/50">poss.</p>
            </div>
          </div>

          <div class="mt-4 flex gap-2.5">
            <button type="button" class="btn-secondary flex-1 text-sm">Exporter en PDF</button>
            <button type="button" class="btn-primary flex-1 text-sm">Partager</button>
          </div>
        </div>
      </div>
    </ion-content>
  `,
})
export class VideoAnalysisPage {
  readonly video = inject(VideoAnalysisService);

  onFileSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (file) {
      this.video.simulateUpload(file.name);
    }
    input.value = '';
  }
}
