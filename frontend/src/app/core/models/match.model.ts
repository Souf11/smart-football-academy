export type ConvocationStatus = 'CONFIRMED' | 'PENDING' | 'UNAVAILABLE';
export type MatchResultStatus = 'win' | 'draw' | 'loss';
export type MatchStatus = 'SCHEDULED' | 'COMPLETED' | 'CANCELLED';

export interface MatchInput {
  teamId: string;
  competition: string;
  homeTeam: string;
  awayTeam: string;
  venue: string;
  home: boolean;
  startsAt: string;
  endsAt: string;
}

export interface MatchFixture extends MatchInput {
  id: string;
  version: number;
  status: MatchStatus;
  convocationPublished: boolean;
  scoreHome: number | null;
  scoreAway: number | null;
  outcome: MatchResultStatus | null;
  formation: string | null;
}

export interface ConvocationEntry {
  playerId: string;
  status: ConvocationStatus;
}

export interface LineupSlot {
  playerId: string;
  jerseyNumber: number;
  x: number;
  y: number;
  goalkeeper: boolean;
  captain: boolean;
}
