import { Injectable, computed, signal } from '@angular/core';
import { Observable, of } from 'rxjs';
import { delay } from 'rxjs/operators';
import { HeatZone, PipelineStep, PlayerMatchStats, VideoJob, VideoReport } from '../models/video-analysis.model';

const STEP_LABELS = [
  'Ingestion de la vidéo',
  'Détection des joueurs et du ballon',
  'Suivi des trajectoires',
  'Séparation des équipes',
  'Calibration du terrain',
  'Identification des joueurs (numéros)',
  'Détection des événements',
  'Rapport',
];

function buildSteps(currentIndex: number): PipelineStep[] {
  return STEP_LABELS.map((label, i) => ({
    order: i + 1,
    label,
    status: i < currentIndex ? 'done' : i === currentIndex ? 'active' : 'upcoming',
  }));
}

const JOB: VideoJob = {
  id: 'job-1',
  matchLabel: 'U15 vs Académie Atlas',
  currentStepIndex: 5,
  steps: buildSteps(5),
  needsCoachValidation: true,
};

interface PlayerOption {
  id: string;
  jerseyNumber: number;
  playerName: string;
}

const PLAYER_OPTIONS: PlayerOption[] = [
  { id: 'p1', jerseyNumber: 10, playerName: 'Youssef El Amrani' },
  { id: 'p2', jerseyNumber: 9, playerName: 'Anas Bennani' },
  { id: 'p6', jerseyNumber: 11, playerName: 'Rayan Chraibi' },
];

const STATS_BY_PLAYER: Record<string, Omit<PlayerMatchStats, 'playerId' | 'jerseyNumber' | 'playerName'>> = {
  p1: { distanceKm: 9.8, sprints: 24, topSpeedKmh: 31, passes: 41, shots: 3, teamPossessionPct: 54 },
  p2: { distanceKm: 8.9, sprints: 29, topSpeedKmh: 33, passes: 18, shots: 6, teamPossessionPct: 54 },
  p6: { distanceKm: 9.2, sprints: 27, topSpeedKmh: 32, passes: 22, shots: 4, teamPossessionPct: 54 },
};

const HEAT_ZONES: Record<string, HeatZone[]> = {
  p1: [
    { x: 58, y: 35, intensity: 0.55 },
    { x: 68, y: 28, intensity: 0.85 },
    { x: 78, y: 42, intensity: 0.9 },
    { x: 62, y: 58, intensity: 0.6 },
    { x: 48, y: 62, intensity: 0.4 },
    { x: 72, y: 65, intensity: 0.45 },
  ],
  p2: [
    { x: 82, y: 30, intensity: 0.9 },
    { x: 88, y: 48, intensity: 0.8 },
    { x: 74, y: 55, intensity: 0.5 },
    { x: 66, y: 22, intensity: 0.45 },
  ],
  p6: [
    { x: 80, y: 70, intensity: 0.85 },
    { x: 70, y: 60, intensity: 0.6 },
    { x: 60, y: 45, intensity: 0.4 },
    { x: 88, y: 55, intensity: 0.7 },
  ],
};

@Injectable({ providedIn: 'root' })
export class VideoAnalysisService {
  private readonly _job = signal<VideoJob>(JOB);
  private readonly _reviewedByCoach = signal(true);
  private readonly _selectedPlayerIndex = signal(0);
  private readonly _uploading = signal(false);
  private readonly _uploadProgress = signal(0);

  readonly job = this._job.asReadonly();
  readonly uploading = this._uploading.asReadonly();
  readonly uploadProgress = this._uploadProgress.asReadonly();
  readonly playerOptions = PLAYER_OPTIONS;

  readonly report = computed<VideoReport>(() => {
    const option = PLAYER_OPTIONS[this._selectedPlayerIndex()];
    return {
      id: 'report-1',
      category: 'U15',
      matchLabel: 'Académie Nord',
      dateLabel: '18 octobre',
      reviewedByCoach: this._reviewedByCoach(),
      heatZones: HEAT_ZONES[option.id],
      stats: { playerId: option.id, jerseyNumber: option.jerseyNumber, playerName: option.playerName, ...STATS_BY_PLAYER[option.id] },
      aiSummary:
        'Le coach relit et valide le texte avant publication. Les alertes de charge sont une aide à la décision, jamais un diagnostic médical.',
    };
  });

  getJob(): Observable<VideoJob> {
    return of(this._job()).pipe(delay(300));
  }

  getReport(): Observable<VideoReport> {
    return of(this.report()).pipe(delay(300));
  }

  validateCurrentStep(): void {
    this._job.update((job) => {
      const nextIndex = Math.min(job.currentStepIndex + 1, STEP_LABELS.length - 1);
      return {
        ...job,
        currentStepIndex: nextIndex,
        steps: buildSteps(nextIndex),
        needsCoachValidation: nextIndex < STEP_LABELS.length - 1,
      };
    });
  }

  cyclePlayer(): void {
    this._selectedPlayerIndex.update((i) => (i + 1) % PLAYER_OPTIONS.length);
  }

  simulateUpload(fileName: string): void {
    if (this._uploading()) return;
    this._uploading.set(true);
    this._uploadProgress.set(0);
    const interval = setInterval(() => {
      this._uploadProgress.update((p) => {
        const next = Math.min(100, p + 12);
        if (next >= 100) {
          clearInterval(interval);
          this._uploading.set(false);
          this._job.set({ ...JOB, matchLabel: fileName, currentStepIndex: 0, steps: buildSteps(0) });
        }
        return next;
      });
    }, 250);
  }

  markReportReviewed(): void {
    this._reviewedByCoach.set(true);
  }
}
