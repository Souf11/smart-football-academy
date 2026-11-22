import { ScheduleStatus } from './training.model';

export interface Match {
  id: string;
  teamId: string;
  competition: string;
  homeTeam: string;
  awayTeam: string;
  venue: string;
  home: boolean;
  startsAt: string;
  status: ScheduleStatus;
  convocationPublished: boolean;
  scoreHome: number | null;
  scoreAway: number | null;
  formation: string | null;
}

export const CONVOCATION_LABELS = {
  PENDING: 'En attente', CONFIRMED: 'Confirmé', UNAVAILABLE: 'Indisponible',
};
export type ConvocationStatus = keyof typeof CONVOCATION_LABELS;

export interface Convocation {
  playerId: string;
  status: ConvocationStatus;
}

export interface LineupSlot {
  jerseyNumber: number;
  x: number;
  y: number;
  isGoalkeeper?: boolean;
  isCaptain?: boolean;
}
