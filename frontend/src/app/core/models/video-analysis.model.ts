export interface HeatZone {
  x: number;
  y: number;
  intensity: number;
}

export interface UploadMetadata {
  teamId: string;
  title: string;
  category: string;
  matchId?: string;
}

export interface VideoAsset extends UploadMetadata {
  id: string;
  contentType: string;
  sizeBytes: number;
  createdAt: string;
}

export type VideoJobStatus = 'QUEUED' | 'DISPATCHED' | 'SUCCEEDED' | 'FAILED';

export interface VideoJob {
  id: string;
  videoId: string;
  status: VideoJobStatus;
  createdAt: string;
}

export interface VideoReport {
  id: string;
  jobId: string;
  videoId: string;
  teamId: string;
  matchId: string | null;
  category: string;
  matchLabel: string;
  completedAt: string;
  reviewedByCoach: boolean;
  identificationValidated: boolean;
  modelVersion: string;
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
    confidence: number;
    heatZones: HeatZone[];
    aiSummary: string;
  };
}
