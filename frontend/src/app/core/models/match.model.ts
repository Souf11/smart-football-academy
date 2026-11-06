export type ConvocationStatus = 'confirmed' | 'pending' | 'unavailable';
export type MatchResultStatus = 'win' | 'draw' | 'loss';

export interface UpcomingMatch {
  id: string;
  competition: string;
  homeTeam: string;
  awayTeam: string;
  dateLabel: string;
  shortDateLabel: string;
  venue: string;
  isHome: boolean;
  convocationPublished: boolean;
  convokedCount: number;
  noResponseCount: number;
}

export interface ConvocationEntry {
  playerId: string;
  playerName: string;
  initials: string;
  position: string;
  status: ConvocationStatus;
}

export interface LineupSlot {
  jerseyNumber: number;
  x: number; // percentage 0-100 across pitch width
  y: number; // percentage 0-100 across pitch height
  isGoalkeeper?: boolean;
  isCaptain?: boolean;
}

export interface MatchResult {
  id: string;
  dateLabel: string;
  home: string;
  away: string;
  scoreHome: number;
  scoreAway: number;
  outcome: MatchResultStatus;
}
