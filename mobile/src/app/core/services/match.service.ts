import { HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { catchError, map, of, throwError } from 'rxjs';
import { Api } from '../api/api';
import { every } from '../api/request-state';
import { Convocation, ConvocationStatus, LineupSlot, Match } from '../models/match.model';

@Injectable({ providedIn: 'root' })
export class MatchService {
  private readonly api = inject(Api);

  list(teamId: string, from: Date, until: Date) {
    return this.api.list<Match>('/matches', { teamId, from: from.toISOString(), until: until.toISOString() });
  }

  roster(matchId: string) {
    return this.api.get<Convocation[]>(`/matches/${matchId}/convocations`);
  }

  ownRoster(matchId: string, playerIds: string[]) {
    return every(playerIds, (playerId) => this.api.get<Convocation>(`/matches/${matchId}/convocations/${playerId}`).pipe(
      catchError((error) => error instanceof HttpErrorResponse && error.status === 404 ? of(null) : throwError(() => error)),
    )).pipe(map((rows) => rows.filter((row): row is Convocation => row !== null)));
  }

  saveRoster(matchId: string, playerIds: string[]) {
    return this.api.put<Convocation[]>(`/matches/${matchId}/convocations`, { playerIds });
  }

  publish(matchId: string) {
    return this.api.post<Match>(`/matches/${matchId}/convocations/publish`);
  }

  respond(matchId: string, playerId: string, status: Exclude<ConvocationStatus, 'PENDING'>) {
    return this.api.put<Convocation>(`/matches/${matchId}/convocations/${playerId}/response`, { status });
  }

  lineup(matchId: string) {
    return this.api.get<Array<LineupSlot & { goalkeeper: boolean; captain: boolean }>>(`/matches/${matchId}/lineup`).pipe(
      map((rows) => rows.map((slot) => ({ ...slot, isGoalkeeper: slot.goalkeeper, isCaptain: slot.captain }))),
    );
  }
}
