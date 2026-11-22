export type SessionStatus = 'SCHEDULED' | 'COMPLETED' | 'CANCELLED';
export type AttendanceStatus = 'PRESENT' | 'ABSENT' | 'LATE' | 'INJURED';

export interface TrainingInput {
  teamId: string;
  title: string;
  location: string;
  startsAt: string;
  endsAt: string;
  facilityId?: string | null;
}

export interface TrainingSession extends TrainingInput {
  id: string;
  version: number;
  status: SessionStatus;
}

export interface AttendanceEntry {
  playerId: string;
  status: AttendanceStatus;
  version: number;
  note: string | null;
}
