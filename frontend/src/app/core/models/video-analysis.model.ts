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
  calibration?: PitchCalibration | null;
}

export interface ImagePoint { x: number; y: number }

export type PitchArea = 'FULL' | 'LEFT_HALF' | 'RIGHT_HALF' | 'LEFT_BOX' | 'RIGHT_BOX';

/** Four corners of a known pitch area: top-left, top-right, bottom-right, bottom-left (fractions of the picture). */
export interface PitchCalibration {
  atSeconds: number;
  area: PitchArea;
  lengthM: number;
  widthM: number;
  points: ImagePoint[];
}

/** Points are [tenths of a second, x, y, width, height]; positions are thousandths of the picture. */
export interface PlayerTrack {
  reportId: string;
  points: number[][];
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
  error: string | null;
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
  calibrated: boolean | null;
  videoSeconds: number | null;
  analysedSeconds: number | null;
  stats: {
    playerId: string;
    jerseyNumber: number;
    playerName: string;
    /** Metrics are null when the analysis could not measure them. */
    distanceKm: number | null;
    sprints: number | null;
    topSpeedKmh: number | null;
    avgSpeedKmh: number | null;
    highIntensityKm: number | null;
    observedSeconds: number | null;
    passes: number | null;
    shots: number | null;
    teamPossessionPct: number | null;
    teamGroup: 'A' | 'B' | null;
    shirtColour: string | null;
    thumbnail: string | null;
    confidence: number;
    heatZones: HeatZone[];
    aiSummary: string;
  };
}
