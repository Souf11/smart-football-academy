import { Injectable, signal } from '@angular/core';
import { Observable, of } from 'rxjs';
import { delay } from 'rxjs/operators';
import { ConvocationEntry, LineupSlot, MatchResult, UpcomingMatch } from '../models/match.model';

const UPCOMING: UpcomingMatch = {
  id: 'm-next',
  competition: 'Championnat',
  homeTeam: 'U15',
  awayTeam: 'Académie Atlas',
  dateLabel: 'Samedi 31 octobre 2026 · 14:30 · Terrain principal',
  shortDateLabel: 'Sam. 14:30',
  venue: 'Domicile',
  isHome: true,
  convocationPublished: false,
  convokedCount: 16,
  noResponseCount: 4,
};

const CONVOCATIONS: ConvocationEntry[] = [
  { playerId: 'p3', playerName: 'Ilyas Berrada', initials: 'IB', position: 'Gardien', status: 'confirmed' },
  { playerId: 'p4', playerName: 'Omar Tazi', initials: 'OT', position: 'Défenseur', status: 'confirmed' },
  { playerId: 'p7', playerName: 'Adam Idrissi', initials: 'AI', position: 'Défenseur', status: 'confirmed' },
  { playerId: 'p1', playerName: 'Youssef El Amrani', initials: 'YE', position: 'Milieu', status: 'pending' },
  { playerId: 'p5', playerName: 'Mehdi Alaoui', initials: 'MA', position: 'Milieu', status: 'unavailable' },
  { playerId: 'p6', playerName: 'Rayan Chraibi', initials: 'RC', position: 'Attaquant', status: 'pending' },
];

const LINEUP: LineupSlot[] = [
  { jerseyNumber: 1, x: 10, y: 50, isGoalkeeper: true },
  { jerseyNumber: 2, x: 28, y: 18 },
  { jerseyNumber: 4, x: 28, y: 40 },
  { jerseyNumber: 5, x: 28, y: 62 },
  { jerseyNumber: 3, x: 28, y: 84 },
  { jerseyNumber: 6, x: 50, y: 30 },
  { jerseyNumber: 8, x: 50, y: 70 },
  { jerseyNumber: 10, x: 62, y: 50, isCaptain: true },
  { jerseyNumber: 7, x: 80, y: 18 },
  { jerseyNumber: 9, x: 80, y: 50 },
  { jerseyNumber: 11, x: 80, y: 82 },
];

const RESULTS: MatchResult[] = [
  { id: 'r1', dateLabel: '18 oct.', home: 'U15', away: 'Académie Nord', scoreHome: 2, scoreAway: 1, outcome: 'win' },
  { id: 'r2', dateLabel: '11 oct.', home: 'Club Rabat', away: 'U15', scoreHome: 1, scoreAway: 1, outcome: 'draw' },
  { id: 'r3', dateLabel: '4 oct.', home: 'U15', away: 'Étoile Sud', scoreHome: 0, scoreAway: 2, outcome: 'loss' },
];

@Injectable({ providedIn: 'root' })
export class MatchService {
  private readonly _upcoming = signal<UpcomingMatch>(UPCOMING);
  private readonly _convocations = signal<ConvocationEntry[]>(CONVOCATIONS);
  private readonly _lineup = signal<LineupSlot[]>(LINEUP);
  private readonly _results = signal<MatchResult[]>(RESULTS);
  private readonly _formation = signal('4-3-3');

  readonly upcoming = this._upcoming.asReadonly();
  readonly convocations = this._convocations.asReadonly();
  readonly lineup = this._lineup.asReadonly();
  readonly results = this._results.asReadonly();
  readonly formation = this._formation.asReadonly();

  getUpcoming(): Observable<UpcomingMatch> {
    return of(this._upcoming()).pipe(delay(250));
  }

  getConvocations(): Observable<ConvocationEntry[]> {
    return of(this._convocations()).pipe(delay(250));
  }

  getResults(): Observable<MatchResult[]> {
    return of(this._results()).pipe(delay(250));
  }

  publishConvocation(): void {
    this._upcoming.update((m) => ({ ...m, convocationPublished: true }));
  }

  remindPending(): void {
    this._convocations.update((list) => list.map((c) => (c.status === 'pending' ? { ...c, status: 'pending' } : c)));
  }
}
