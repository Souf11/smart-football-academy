import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { catchError, of, throwError } from 'rxjs';
import { getAllPages } from '../api/api-page';
import { ConvocationEntry, ConvocationStatus, LineupSlot, MatchFixture, MatchInput } from '../models/match.model';

const URL = '/api/v1/matches';

@Injectable({ providedIn: 'root' })
export class MatchService {
  private readonly http = inject(HttpClient);

  list(teamId: string, from: string, until: string) {
    return getAllPages<MatchFixture>(this.http, URL, { teamId, from, until });
  }

  get(id: string) { return this.http.get<MatchFixture>(`${URL}/${id}`); }
  create(input: MatchInput) { return this.http.post<MatchFixture>(URL, input); }
  update(fixture: MatchFixture, input: MatchInput) {
    return this.http.put<MatchFixture>(`${URL}/${fixture.id}`, input, { params: { version: fixture.version } });
  }
  roster(id: string) { return this.http.get<ConvocationEntry[]>(`${URL}/${id}/convocations`); }
  saveRoster(id: string, playerIds: string[]) { return this.http.put<ConvocationEntry[]>(`${URL}/${id}/convocations`, { playerIds }); }
  publish(id: string) { return this.http.post<MatchFixture>(`${URL}/${id}/convocations/publish`, {}); }

  ownConvocation(id: string, playerId: string) {
    return this.http.get<ConvocationEntry>(`${URL}/${id}/convocations/${playerId}`).pipe(
      catchError((error: HttpErrorResponse) => error.status === 404 ? of(null) : throwError(() => error)),
    );
  }

  respond(id: string, playerId: string, status: ConvocationStatus) {
    return this.http.put<ConvocationEntry>(`${URL}/${id}/convocations/${playerId}/response`, { status });
  }

  lineup(id: string) { return this.http.get<LineupSlot[]>(`${URL}/${id}/lineup`); }
  saveLineup(id: string, slots: LineupSlot[]) { return this.http.put<LineupSlot[]>(`${URL}/${id}/lineup`, slots); }
  formation(id: string, formation: string) {
    return this.http.put<MatchFixture>(`${URL}/${id}/formation`, { formation });
  }
  result(id: string, scoreHome: number, scoreAway: number) {
    return this.http.put<MatchFixture>(`${URL}/${id}/result`, { scoreHome, scoreAway });
  }

  cancel(id: string) { return this.http.post<MatchFixture>(`${URL}/${id}/cancel`, {}); }
}
