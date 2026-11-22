import { Injectable, inject } from '@angular/core';
import { from, map, mergeMap, of, reduce } from 'rxjs';
import { Api } from '../api/api';
import { Player } from '../models/player.model';
import { AuthService } from './auth.service';

@Injectable({ providedIn: 'root' })
export class PlayerService {
  private readonly api = inject(Api);
  private readonly auth = inject(AuthService);

  list(teamId?: string) {
    if (this.auth.hasRole('admin', 'technical_director', 'coach', 'medical')) {
      if (!teamId && this.auth.hasRole('coach') && !this.auth.hasRole('admin', 'technical_director')) {
        return from(this.auth.currentUser()?.teamIds ?? []).pipe(
          mergeMap((id) => this.api.list<Player>('/players', { teamId: id }), 3),
          reduce((players, roster) => {
            roster.forEach((player) => players.set(player.id, player));
            return players;
          }, new Map<string, Player>()),
          map((players) => [...players.values()].sort((left, right) =>
            left.lastName.localeCompare(right.lastName, 'fr') || left.firstName.localeCompare(right.firstName, 'fr'))),
        );
      }
      return this.api.list<Player>('/players', teamId ? { teamId } : {});
    }
    if (!this.auth.hasRole('parent', 'player')) return of([]);
    return this.api.list<Player>('/players/mine').pipe(
      map((players) => teamId ? players.filter((player) => player.teamId === teamId || player.teamIds.includes(teamId)) : players),
    );
  }

  listAssigned() {
    const scope = new Set(this.auth.currentUser()?.playerIds ?? []);
    return scope.size ? this.list().pipe(map((players) => players.filter((player) => scope.has(player.id)))) : of([]);
  }
}
