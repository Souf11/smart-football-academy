import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Observable, from, map, mergeMap, of, reduce, tap } from 'rxjs';
import { getAllPages } from '../api/api-page';
import { Player, PlayerConsent, PlayerDocument, PlayerInput } from '../models/player.model';
import { AuthService } from './auth.service';

const PLAYERS_URL = '/api/v1/players';

@Injectable({ providedIn: 'root' })
export class PlayerService {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthService);
  private readonly playersStore = signal<Player[]>([]);
  readonly players = this.playersStore.asReadonly();

  list(category?: string, query?: string): Observable<Player[]> {
    const current = this.auth.currentUser();
    const canList = this.auth.hasAnyRole('admin', 'technical_director', 'coach', 'medical');
    const requiresTeam = this.auth.hasAnyRole('coach') && !this.auth.hasAnyRole('admin', 'technical_director');

    const source = !canList
      ? getAllPages<Player>(this.http, `${PLAYERS_URL}/mine`)
      : requiresTeam
        ? from(current?.teamIds ?? []).pipe(
          mergeMap((id) => this.byTeam(id), 3),
          reduce((players, team) => {
            team.forEach((player) => players.set(player.id, player));
            return players;
          }, new Map<string, Player>()),
          map((players) => Array.from(players.values())),
        )
        : getAllPages<Player>(this.http, PLAYERS_URL);

    return source.pipe(
      map((players) => players.sort((a, b) => a.lastName.localeCompare(b.lastName, 'fr') || a.firstName.localeCompare(b.firstName, 'fr'))),
      tap((players) => this.playersStore.set(players)),
      map((players) => {
        const nameFilter = query?.trim().toLocaleLowerCase('fr');
        return players.filter((player) => (!category || category === 'Toutes' || player.category === category)
          && (!nameFilter || `${player.firstName} ${player.lastName}`.toLocaleLowerCase('fr').includes(nameFilter)));
      }),
    );
  }

  byTeam(teamId: string): Observable<Player[]> {
    if (!this.auth.hasAnyRole('admin', 'technical_director', 'coach', 'medical')) {
      return this.list().pipe(map((players) => players.filter((player) => player.teamIds.includes(teamId))));
    }
    return getAllPages<Player>(this.http, PLAYERS_URL, new HttpParams().set('teamId', teamId));
  }

  listAssigned(): Observable<Player[]> {
    const scope = new Set(this.auth.currentUser()?.playerIds ?? []);
    return scope.size ? this.list().pipe(map((players) => players.filter((player) => scope.has(player.id)))) : of([]);
  }

  get(id: string): Observable<Player> {
    return this.http.get<Player>(`${PLAYERS_URL}/${id}`);
  }

  create(input: PlayerInput): Observable<Player> {
    return this.http.post<Player>(PLAYERS_URL, input);
  }

  update(id: string, input: PlayerInput): Observable<Player> {
    return this.http.put<Player>(`${PLAYERS_URL}/${id}`, input);
  }

  preregister(player: PlayerInput, guardian: { guardianName: string; relationship: string; phone: string }): Observable<Player> {
    return this.http.post<Player>('/api/v1/player-preregistrations', { player, ...guardian });
  }

  approve(id: string): Observable<Player> {
    return this.http.post<Player>(`${PLAYERS_URL}/${id}/approve`, {});
  }

  addTeam(id: string, teamId: string): Observable<unknown> {
    return this.http.put(`${PLAYERS_URL}/${id}/teams/${teamId}`, {});
  }

  removeTeam(id: string, teamId: string): Observable<void> {
    return this.http.delete<void>(`${PLAYERS_URL}/${id}/teams/${teamId}`);
  }

  documents(id: string): Observable<PlayerDocument[]> {
    return getAllPages<PlayerDocument>(this.http, `${PLAYERS_URL}/${id}/documents`);
  }

  upload(id: string, payload: FormData): Observable<PlayerDocument> {
    return this.http.post<PlayerDocument>(`${PLAYERS_URL}/${id}/documents`, payload);
  }

  download(id: string, documentId: string): Observable<{ url: string; expiresInSeconds: number }> {
    return this.http.get<{ url: string; expiresInSeconds: number }>(`${PLAYERS_URL}/${id}/documents/${documentId}/download`);
  }

  consents(id: string): Observable<PlayerConsent[]> {
    return getAllPages<PlayerConsent>(this.http, `${PLAYERS_URL}/${id}/consents`);
  }

  recordConsent(id: string, consent: Pick<PlayerConsent, 'purpose' | 'granted' | 'policyVersion'>): Observable<PlayerConsent> {
    return this.http.post<PlayerConsent>(`${PLAYERS_URL}/${id}/consents`, consent);
  }
}
