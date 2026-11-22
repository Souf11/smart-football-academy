import { Injectable, inject } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { catchError, forkJoin, of, throwError } from 'rxjs';
import { Api } from '../api/api';
import { operationId } from '../api/operation-id';
import { every } from '../api/request-state';
import { AttendanceEntry, AttendanceStatus, TrainingSession } from '../models/training.model';
import { AuthService } from './auth.service';
import { PlayerService } from './player.service';

@Injectable({ providedIn: 'root' })
export class TrainingService {
  private readonly api = inject(Api);
  private readonly auth = inject(AuthService);
  private readonly players = inject(PlayerService);

  list(teamId: string, from: Date, until: Date) {
    return this.api.list<TrainingSession>('/trainings', { teamId, from: from.toISOString(), until: until.toISOString() });
  }

  attendance(session: TrainingSession) {
    const path = `/trainings/${session.id}/attendance`;
    const entries = this.auth.hasRole('admin', 'technical_director', 'coach', 'medical')
      ? this.api.get<AttendanceEntry[]>(path)
      : every(this.auth.currentUser()?.playerIds ?? [], (id) => this.api.get<AttendanceEntry>(`${path}/${id}`).pipe(
          catchError((error) => error instanceof HttpErrorResponse && error.status === 404 ? of(null) : throwError(() => error)),
        ));
    return forkJoin({ entries, players: this.players.list(session.teamId) });
  }

  record(sessionId: string, playerId: string, status: AttendanceStatus, current?: AttendanceEntry) {
    return this.api.put<AttendanceEntry>(`/trainings/${sessionId}/attendance/${playerId}`, {
      operationId: operationId(),
      expectedVersion: current?.version ?? 0,
      status,
      note: current?.note ?? null,
    });
  }
}
