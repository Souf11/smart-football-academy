export type PipelineStepStatus = 'done' | 'active' | 'upcoming';

export interface PipelineStep {
  order: number;
  label: string;
  status: PipelineStepStatus;
}

export interface VideoJob {
  id: string;
  matchLabel: string;
  currentStepIndex: number;
  steps: PipelineStep[];
  needsCoachValidation: boolean;
}

export interface PlayerMatchStats {
  playerId: string;
  jerseyNumber: number;
  playerName: string;
  distanceKm: number;
  sprints: number;
  topSpeedKmh: number;
  passes: number;
  shots: number;
  teamPossessionPct: number;
}

export interface HeatZone {
  x: number;
  y: number;
  intensity: number; // 0-1
}

export interface VideoReport {
  id: string;
  category: string;
  matchLabel: string;
  dateLabel: string;
  reviewedByCoach: boolean;
  heatZones: HeatZone[];
  stats: PlayerMatchStats;
  aiSummary: string;
}
