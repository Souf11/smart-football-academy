import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { catchError, of, throwError } from 'rxjs';
import { getAllPages } from '../api/api-page';
import { AttendanceEntry, AttendanceStatus, SessionStatus, TrainingInput, TrainingSession } from '../models/training.model';

const URL = '/api/v1/trainings';

@Injectable({ providedIn: 'root' })
export class TrainingService {
  private readonly http = inject(HttpClient);

  list(teamId: string, from: string, until: string) {
    return getAllPages<TrainingSession>(this.http, URL, { teamId, from, until });
  }

  create(input: TrainingInput) {
    return this.http.post<TrainingSession>(URL, input);
  }

  update(session: TrainingSession, input: TrainingInput) {
    return this.http.put<TrainingSession>(`${URL}/${session.id}`, input, { params: { version: session.version } });
  }

  attendanceExport(id: string) {
    return this.http.get(`${URL}/${id}/attendance/export`, { responseType: 'blob' });
  }

  status(id: string, status: SessionStatus) {
    return this.http.post<TrainingSession>(`${URL}/${id}/status/${status}`, {});
  }

  attendance(id: string) {
    return this.http.get<AttendanceEntry[]>(`${URL}/${id}/attendance`);
  }

  ownAttendance(id: string, playerId: string) {
    return this.http.get<AttendanceEntry>(`${URL}/${id}/attendance/${playerId}`).pipe(
      catchError((error: HttpErrorResponse) => error.status === 404 ? of(null) : throwError(() => error)),
    );
  }

  saveAttendance(id: string, playerId: string, status: AttendanceStatus, entry?: AttendanceEntry) {
    return this.http.put<AttendanceEntry>(`${URL}/${id}/attendance/${playerId}`, {
      status,
      operationId: crypto.randomUUID(),
      expectedVersion: entry?.version ?? 0,
      note: entry?.note ?? null,
    });
  }
}
