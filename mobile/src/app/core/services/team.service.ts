import { Injectable, inject } from '@angular/core';
import { Api } from '../api/api';
import { Team } from '../models/team.model';

@Injectable({ providedIn: 'root' })
export class TeamService {
  private readonly api = inject(Api);
  list() {
    return this.api.list<Team>('/teams');
  }
}
