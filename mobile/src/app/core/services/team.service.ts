import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable, of } from 'rxjs';
import { delay, map } from 'rxjs/operators';
import { Team } from '../models/team.model';
import { PlayerService } from './player.service';

interface TeamSeed extends Omit<Team, 'playerCount'> {}

const TEAM_SEEDS: TeamSeed[] = [
  { id: 'u9', category: 'U9', name: 'Poussins', coachName: 'Nadia L.', isOwn: false, nextSessionLabel: 'Sam. 10:00', nextSessionIsMatch: false },
  { id: 'u11', category: 'U11', name: 'Benjamins', coachName: 'Samir H.', isOwn: false, nextSessionLabel: 'Lun. 17:00', nextSessionIsMatch: false },
  { id: 'u13', category: 'U13', name: 'Minimes', coachName: 'Hicham R.', isOwn: false, nextSessionLabel: 'Lun. 17:30', nextSessionIsMatch: false },
  { id: 'u15', category: 'U15', name: 'Cadets', coachName: 'Karim B.', isOwn: true, nextSessionLabel: 'Sam. 14:30', nextSessionIsMatch: true },
  { id: 'u17', category: 'U17', name: 'Juniors', coachName: 'Rachid M.', isOwn: false, nextSessionLabel: 'Mer. 18:30', nextSessionIsMatch: false },
  { id: 'u19', category: 'U19', name: 'Seniors espoirs', coachName: 'Salma Z.', isOwn: false, nextSessionLabel: 'Mer. 20:00', nextSessionIsMatch: false },
];

@Injectable({ providedIn: 'root' })
export class TeamService {
  private readonly playerService = inject(PlayerService);
  private readonly _seeds = signal<TeamSeed[]>(TEAM_SEEDS);

  readonly teams = computed<Team[]>(() =>
    this._seeds().map((seed) => ({ ...seed, playerCount: this.playerService.countByCategory(seed.category) }))
  );

  list(): Observable<Team[]> {
    return of(this.teams()).pipe(delay(250));
  }

  get(id: string): Team | undefined {
    return this.teams().find((t) => t.id === id);
  }
}
