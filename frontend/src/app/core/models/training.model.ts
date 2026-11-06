export type SessionKind = 'mine' | 'match' | 'other';

export interface TrainingSession {
  id: string;
  date: string; // ISO date yyyy-MM-dd
  time: string;
  category: string;
  title: string;
  location: string;
  kind: SessionKind;
}

export interface AttendanceEntry {
  playerId: string;
  playerName: string;
  initials: string;
  present: boolean;
}
