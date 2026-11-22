export interface VideoAsset {
  id: string;
  title: string;
  teamId: string;
  matchId: string | null;
  createdAt: string;
}

export const JOB_LABELS = {
  QUEUED: 'En file d’attente', DISPATCHED: 'Analyse lancée', SUCCEEDED: 'Terminée', FAILED: 'Échec',
};

export interface VideoJob {
  id: string;
  videoId: string;
  status: keyof typeof JOB_LABELS;
  createdAt: string;
}

export interface HeatZone {
  x: number;
  y: number;
  intensity: number;
}

export interface VideoReport {
  id: string;
  videoId: string;
  teamId: string;
  category: string;
  matchLabel: string;
  completedAt: string;
  reviewedByCoach: boolean;
  identificationValidated: boolean;
  version: number;
  stats: {
    playerId: string;
    jerseyNumber: number;
    playerName: string;
    distanceKm: number;
    sprints: number;
    topSpeedKmh: number;
    passes: number;
    shots: number;
    teamPossessionPct: number;
    heatZones: HeatZone[];
    aiSummary: string;
  };
}
