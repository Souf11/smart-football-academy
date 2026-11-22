import { HttpClient } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Observable, map, tap } from 'rxjs';
import { getAllPages } from '../api/api-page';
import { Branch, Coach, Team, TeamInput } from '../models/team.model';
import { AuthService } from './auth.service';

const TEAMS_URL = '/api/v1/teams';

@Injectable({ providedIn: 'root' })
export class TeamService {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthService);
  private readonly teamsStore = signal<Team[]>([]);
  readonly teams = this.teamsStore.asReadonly();

  list(): Observable<Team[]> {
    return getAllPages<Omit<Team, 'isOwn'>>(this.http, TEAMS_URL).pipe(
      map((teams) => {
        const assigned = this.auth.currentUser()?.teamIds ?? [];
        const canAccessAll = this.auth.hasAnyRole('admin', 'technical_director');
        return teams.filter((team) => canAccessAll || assigned.includes(team.id))
          .map((team) => ({ ...team, isOwn: assigned.includes(team.id) }));
      }),
      tap((teams) => this.teamsStore.set(teams)),
    );
  }

  get(id: string): Team | undefined {
    return this.teamsStore().find((team) => team.id === id);
  }

  save(input: TeamInput, id?: string): Observable<Team> {
    return id ? this.http.put<Team>(`${TEAMS_URL}/${id}`, input) : this.http.post<Team>(TEAMS_URL, input);
  }

  branches(): Observable<Branch[]> {
    return getAllPages<Branch>(this.http, '/api/v1/branches');
  }

  addBranch(input: Omit<Branch, 'id'>): Observable<Branch> {
    return this.http.post<Branch>('/api/v1/branches', input);
  }

  coaches(): Observable<Coach[]> {
    return getAllPages<Coach>(this.http, '/api/v1/coaches');
  }
}
