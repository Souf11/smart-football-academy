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
  error: string | null;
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
  calibrated: boolean | null;
  version: number;
  stats: {
    playerId: string;
    jerseyNumber: number;
    playerName: string;
    /** Metrics are null when the analysis could not measure them. */
    distanceKm: number | null;
    sprints: number | null;
    topSpeedKmh: number | null;
    passes: number | null;
    shots: number | null;
    teamPossessionPct: number | null;
    thumbnail: string | null;
    heatZones: HeatZone[];
    aiSummary: string;
  };
}
