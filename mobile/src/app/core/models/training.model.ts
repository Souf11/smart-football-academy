export type ScheduleStatus = 'SCHEDULED' | 'COMPLETED' | 'CANCELLED';

export const SCHEDULE_LABELS: Record<ScheduleStatus, string> = {
  SCHEDULED: 'Prévu', COMPLETED: 'Terminé', CANCELLED: 'Annulé',
};

export interface TrainingSession {
  id: string;
  teamId: string;
  title: string;
  location: string;
  startsAt: string;
  endsAt: string;
  status: ScheduleStatus;
}

export const ATTENDANCE_LABELS = {
  PRESENT: 'Présent', ABSENT: 'Absent', LATE: 'En retard', INJURED: 'Blessé',
};
export type AttendanceStatus = keyof typeof ATTENDANCE_LABELS;

export interface AttendanceEntry {
  playerId: string;
  version: number;
  status: AttendanceStatus;
  note: string | null;
}
