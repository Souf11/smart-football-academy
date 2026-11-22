import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { catchError, finalize, forkJoin, map, of, switchMap } from 'rxjs';
import { TrainingService } from '../../core/services/training.service';
import { MatchService } from '../../core/services/match.service';
import { TeamService } from '../../core/services/team.service';
import { PlayerService } from '../../core/services/player.service';
import { AuthService } from '../../core/services/auth.service';
import { AttendanceEntry, AttendanceStatus, SessionStatus, TrainingSession } from '../../core/models/training.model';
import { downloadFile, localDate, localDateTime, requestError } from '../../core/api/feature-api';
import { MatchFixture } from '../../core/models/match.model';
import { PageHeaderComponent } from '../../shared/ui/page-header/page-header.component';

const ATTENDANCE_LABELS: Record<AttendanceStatus, string> = {
  PRESENT: 'Présent', ABSENT: 'Absent', LATE: 'En retard', INJURED: 'Blessé',
};

const SESSION_LABELS: Record<SessionStatus, string> = {
  SCHEDULED: 'Planifiée', COMPLETED: 'Terminée', CANCELLED: 'Annulée',
};

function shiftDay(date: Date, by: number): Date {
  const copy = new Date(date);
  copy.setDate(copy.getDate() + by);
  return copy;
}

@Component({
  selector: 'sfa-trainings',
  standalone: true,
  imports: [DatePipe, FormsModule, PageHeaderComponent, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sfa-page-header title="Entraînements">
      @if (canEdit()) {
        <button type="button" class="btn-primary" [disabled]="!teamId() || loading() || busy()" (click)="openNew()">
          Nouvelle séance
        </button>
      }
    </sfa-page-header>

    <div class="mb-4 flex flex-wrap items-end gap-3">
      <label class="text-sm font-semibold">Équipe
        <select class="input-field mt-1 min-w-48" [ngModel]="teamId()" (ngModelChange)="chooseTeam($event)">
          <option value="" disabled>Choisir une équipe</option>
          @for (team of teams.teams(); track team.id) {
            <option [value]="team.id">{{ team.name }}</option>
          }
        </select>
      </label>
      <div class="ml-auto flex items-center gap-2">
        <button type="button" class="btn-secondary" aria-label="Semaine précédente" (click)="shiftWeek(-7)">‹</button>
        <span class="text-sm">{{ weekStart() | date:'dd/MM' }} – {{ weekEnd() | date:'dd/MM/yyyy' }}</span>
        <button type="button" class="btn-secondary" aria-label="Semaine suivante" (click)="shiftWeek(7)">›</button>
      </div>
    </div>

    @if (error()) { <p class="mb-4 text-sm text-rose-700" role="alert">{{ error() }}</p> }
    @if (createOpen()) {
      <form class="card mb-4 grid gap-3 sm:grid-cols-2" #newSession="ngForm" (ngSubmit)="create()">
        <label class="text-sm font-semibold">Titre<input class="input-field mt-1" name="title" [(ngModel)]="draft.title" maxlength="160" required /></label>
        <label class="text-sm font-semibold">Lieu<input class="input-field mt-1" name="location" [(ngModel)]="draft.location" maxlength="200" required /></label>
        <label class="text-sm font-semibold">Début<input class="input-field mt-1" type="datetime-local" name="startsAt" [(ngModel)]="draft.startsAt" required /></label>
        <label class="text-sm font-semibold">Fin<input class="input-field mt-1" type="datetime-local" name="endsAt" [(ngModel)]="draft.endsAt" required /></label>
        <div class="flex flex-wrap gap-2">
          <button class="btn-primary" [disabled]="newSession.invalid || busy() || loading()" type="submit">{{ editing() ? 'Enregistrer la séance' : 'Créer la séance' }}</button>
          <button class="btn-secondary" [disabled]="busy()" type="button" (click)="createOpen.set(false)">Fermer</button>
        </div>
      </form>
    }

    <section class="card" aria-label="Calendrier hebdomadaire">
      @if (loading()) { <p role="status" class="text-sm text-night-900/60">Chargement des séances…</p> }
      @else if (!teamId()) { <p class="text-sm text-night-900/60">Aucune équipe disponible.</p> }
      @else {
        <div class="grid gap-3 sm:grid-cols-2 lg:grid-cols-7">
          @for (day of days(); track day.key) {
            <div>
              <p class="mb-2 border-b pb-2 text-sm font-semibold">{{ day.date | date:'EEE dd/MM' }}</p>
              @for (session of sessionsByDay().get(day.key) ?? []; track session.id) {
                <button class="mb-2 block w-full rounded-lg border p-2 text-left text-xs" type="button"
                        [class.border-pitch]="selectedId() === session.id"
                        [attr.aria-pressed]="selectedId() === session.id" (click)="selectSession(session.id)">
                  <strong>{{ session.startsAt | date:'HH:mm' }} · {{ session.title }}</strong>
                  <span class="block">{{ session.location }}</span>
                  <span>{{ sessionLabels[session.status] }}</span>
                </button>
              }
              @for (match of matchesByDay().get(day.key) ?? []; track match.id) {
                <a class="mb-2 block rounded-lg border border-amber-200 bg-amber-50 p-2 text-xs" routerLink="/matchs"
                   [queryParams]="{ teamId: match.teamId, matchId: match.id, year: dateYear(match.startsAt) }">
                  <strong>{{ match.startsAt | date:'HH:mm' }} · {{ match.homeTeam }} – {{ match.awayTeam }}</strong>
                  <span class="block">{{ match.venue }}</span>
                </a>
              }
              @if (!sessionsByDay().get(day.key)?.length && !matchesByDay().get(day.key)?.length) {
                <p class="text-xs text-night-900/55">Aucune activité</p>
              }
            </div>
          }
        </div>
      }
    </section>

    @if (selectedSession(); as session) {
      <section class="card mt-4">
        <div class="mb-4 flex flex-wrap items-center justify-between gap-2">
          <div>
            <h2 class="font-display text-xl font-bold">{{ session.title }}</h2>
            <p class="text-sm text-night-900/65">{{ session.startsAt | date:'dd/MM/yyyy HH:mm' }} · {{ session.location }} · {{ sessionLabels[session.status] }}</p>
          </div>
          <div class="flex flex-wrap gap-2">
            @if (canReadAllAttendance()) {
              <button type="button" class="btn-secondary" [disabled]="busy()" (click)="exportAttendance(session.id)">Exporter les présences</button>
            }
            @if (canEdit() && session.status === 'SCHEDULED') {
              <button type="button" class="btn-secondary" [disabled]="busy()" (click)="openEdit(session)">Modifier</button>
              <button type="button" class="btn-secondary" [disabled]="busy()" (click)="setStatus(session, 'COMPLETED')">Terminer</button>
              <button type="button" class="btn-secondary" [disabled]="busy()" (click)="setStatus(session, 'CANCELLED')">Annuler la séance</button>
            }
          </div>
        </div>

        <h3 class="mb-2 font-semibold">Présences</h3>
        @if (attendanceLoading()) { <p role="status" class="text-sm text-night-900/60">Chargement des présences…</p> }
        @else {
          <div class="divide-y">
            @for (player of roster(); track player.id) {
              <label class="flex items-center justify-between gap-4 py-2 text-sm">
                {{ player.name }}
                @if (canEdit() && session.status === 'SCHEDULED') {
                  <select class="input-field max-w-48" [ngModel]="player.record?.status ?? ''"
                          (ngModelChange)="markAttendance(session.id, player.id, $event, player.record)"
                          [disabled]="attendanceBusy().has(player.id)">
                    <option value="" disabled>Non renseigné</option>
                    @for (status of attendanceStatuses; track status) {
                      <option [value]="status">{{ attendanceLabels[status] }}</option>
                    }
                  </select>
                } @else {
                  <span>{{ player.record ? attendanceLabels[player.record.status] : 'Non renseigné' }}</span>
                }
              </label>
            } @empty { <p class="text-sm text-night-900/60">Aucune présence à afficher.</p> }
          </div>
        }
      </section>
    }
  `,
})
export class TrainingsComponent {
  private readonly api = inject(TrainingService);
  private readonly matchApi = inject(MatchService);
  private readonly auth = inject(AuthService);
  private readonly players = inject(PlayerService);
  private readonly destroyRef = inject(DestroyRef);
  readonly teams = inject(TeamService);
  readonly error = signal('');
  readonly loading = signal(false);
  readonly busy = signal(false);
  readonly createOpen = signal(false);
  readonly editing = signal<TrainingSession | null>(null);
  readonly teamId = signal('');
  readonly selectedId = signal('');
  readonly attendanceLoading = signal(false);
  readonly attendanceBusy = signal(new Set<string>());
  readonly attendanceStatuses = Object.keys(ATTENDANCE_LABELS) as AttendanceStatus[];
  readonly attendanceLabels = ATTENDANCE_LABELS;
  readonly sessionLabels = SESSION_LABELS;
  readonly canEdit = computed(() => this.hasRole('technical_director', 'coach'));
  readonly canReadAllAttendance = computed(() => this.hasRole('admin', 'technical_director', 'coach', 'medical'));
  readonly sessions = signal<TrainingSession[]>([]);
  readonly matches = signal<MatchFixture[]>([]);
  readonly roster = signal<{ id: string; name: string; record?: AttendanceEntry }[]>([]);
  readonly weekStart = signal(shiftDay(new Date(`${localDate()}T00:00:00`), -((new Date().getDay() + 6) % 7)));
  readonly weekEnd = computed(() => shiftDay(this.weekStart(), 6));
  readonly days = computed(() => Array.from({ length: 7 }, (_, index) => {
    const date = shiftDay(this.weekStart(), index);
    return { key: localDate(date), date };
  }));
  readonly selectedSession = computed(() => this.sessions().find((session) => session.id === this.selectedId()));
  readonly sessionsByDay = computed(() => {
    const grouped = new Map<string, TrainingSession[]>();
    for (const session of this.sessions()) {
      const day = localDate(new Date(session.startsAt));
      grouped.set(day, [...(grouped.get(day) ?? []), session]);
    }
    return grouped;
  });
  readonly matchesByDay = computed(() => {
    const grouped = new Map<string, MatchFixture[]>();
    for (const match of this.matches()) {
      if (match.status === 'CANCELLED') continue;
      const day = localDate(new Date(match.startsAt));
      grouped.set(day, [...(grouped.get(day) ?? []), match]);
    }
    return grouped;
  });
  private readonly params = computed(() => ({ teamId: this.teamId(), start: this.weekStart() }));
  draft = { title: '', location: '', startsAt: '', endsAt: '' };

  constructor() {
    this.teams.list().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (teams) => this.teamId.set(teams[0]?.id ?? ''),
      error: (error) => this.error.set(requestError(error, 'Impossible de charger les équipes.')),
    });
    toObservable(this.params).pipe(
      switchMap(({ teamId, start }) => {
        this.sessions.set([]);
        this.matches.set([]);
        this.selectedId.set('');
        if (!teamId) return of({ sessions: [], matches: [] });
        this.loading.set(true);
        const from = start.toISOString();
        const until = shiftDay(start, 7).toISOString();
        return forkJoin({
          sessions: this.api.list(teamId, from, until).pipe(
            catchError((error) => { this.error.set(requestError(error, 'Impossible de charger les séances.')); return of([]); }),
          ),
          matches: this.matchApi.list(teamId, from, until).pipe(
            catchError((error) => { this.error.set(requestError(error, 'Impossible de charger les matchs.')); return of([]); }),
          ),
        }).pipe(
          finalize(() => this.loading.set(false)),
        );
      }),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe(({ sessions, matches }) => { this.sessions.set(sessions); this.matches.set(matches); });
    toObservable(this.selectedId).pipe(
      switchMap((id) => {
        this.roster.set([]);
        if (!id) return of([]);
        this.attendanceLoading.set(true);
        return this.loadAttendance(id).pipe(
          catchError((error) => { this.error.set(requestError(error, 'Impossible de charger les présences.')); return of([]); }),
          finalize(() => this.attendanceLoading.set(false)),
        );
      }),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((roster) => this.roster.set(roster));
  }

  private hasRole(...roles: string[]): boolean {
    return this.auth.currentUser()?.roles.some((role) => roles.includes(role)) ?? false;
  }

  private loadAttendance(id: string) {
    if (this.canReadAllAttendance()) {
      return forkJoin({ records: this.api.attendance(id), players: this.players.byTeam(this.teamId()) }).pipe(
        map(({ records, players }) => players.map((player) => ({
          id: player.id,
          name: `${player.firstName} ${player.lastName}`,
          record: records.find((entry) => entry.playerId === player.id),
        }))),
      );
    }
    return this.players.byTeam(this.teamId()).pipe(
      switchMap((players) => players.length ? forkJoin(players.map((player) =>
        this.api.ownAttendance(id, player.id).pipe(map((record) => ({
          id: player.id, name: `${player.firstName} ${player.lastName}`, record: record ?? undefined,
        }))),
      )) : of([])),
    );
  }

  chooseTeam(id: string): void {
    this.error.set('');
    this.createOpen.set(false);
    this.teamId.set(id);
  }

  selectSession(id: string): void {
    this.error.set('');
    this.selectedId.set(id);
  }

  shiftWeek(by: number): void {
    this.error.set('');
    this.weekStart.update((date) => shiftDay(date, by));
  }

  dateYear(value: string): number { return new Date(value).getFullYear(); }

  openNew(): void {
    this.editing.set(null);
    this.draft = { title: '', location: '', startsAt: '', endsAt: '' };
    this.createOpen.set(true);
  }

  openEdit(session: TrainingSession): void {
    this.editing.set(session);
    this.draft = {
      title: session.title, location: session.location, startsAt: localDateTime(session.startsAt), endsAt: localDateTime(session.endsAt),
    };
    this.createOpen.set(true);
  }

  create(): void {
    const { title, location, startsAt, endsAt } = this.draft;
    const teamId = this.teamId();
    const start = new Date(startsAt);
    const end = new Date(endsAt);
    this.error.set('');
    if (!title.trim() || !location.trim() || !teamId || !(end > start)) {
      this.error.set('Renseignez la séance et choisissez une heure de fin après le début.');
      return;
    }
    this.busy.set(true);
    const session = this.editing();
    const input = {
      teamId, title: title.trim(), location: location.trim(), startsAt: start.toISOString(), endsAt: end.toISOString(),
      facilityId: session?.facilityId,
    };
    const request = session ? this.api.update(session, input) : this.api.create(input);
    request.pipe(
      finalize(() => this.busy.set(false)), takeUntilDestroyed(this.destroyRef),
    ).subscribe({
      next: (session) => {
        this.createOpen.set(false);
        this.draft = { title: '', location: '', startsAt: '', endsAt: '' };
        if (this.teamId() !== teamId) return;
        if (start >= this.weekStart() && start < shiftDay(this.weekStart(), 7)) {
          this.sessions.update((sessions) => [...sessions.filter((item) => item.id !== session.id), session]
            .sort((a, b) => a.startsAt.localeCompare(b.startsAt)));
          this.selectedId.set(session.id);
        } else {
          this.weekStart.set(shiftDay(new Date(`${localDate(start)}T00:00:00`), -((start.getDay() + 6) % 7)));
        }
      },
      error: (error) => this.error.set(requestError(error, 'Impossible d’enregistrer la séance.')),
    });
  }

  setStatus(session: TrainingSession, status: SessionStatus): void {
    if (status === 'CANCELLED' && !window.confirm('Annuler cette séance ?')) return;
    this.error.set('');
    this.busy.set(true);
    this.api.status(session.id, status).pipe(
      finalize(() => this.busy.set(false)), takeUntilDestroyed(this.destroyRef),
    ).subscribe({
      next: (updated) => this.sessions.update((sessions) => sessions.map((s) => s.id === updated.id ? updated : s)),
      error: (error) => this.error.set(requestError(error, 'Impossible de modifier la séance.')),
    });
  }

  exportAttendance(id: string): void {
    this.error.set('');
    this.busy.set(true);
    this.api.attendanceExport(id).pipe(
      finalize(() => this.busy.set(false)), takeUntilDestroyed(this.destroyRef),
    ).subscribe({
      next: (blob) => downloadFile(blob, `presences-${id}.xlsx`),
      error: (error) => this.error.set(requestError(error, 'Impossible d’exporter les présences.')),
    });
  }

  markAttendance(id: string, playerId: string, status: AttendanceStatus, entry?: AttendanceEntry): void {
    this.error.set('');
    this.attendanceBusy.update((busy) => new Set([...busy, playerId]));
    this.api.saveAttendance(id, playerId, status, entry).pipe(
      finalize(() => this.attendanceBusy.update((busy) => new Set([...busy].filter((key) => key !== playerId)))),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe({
      next: (record) => {
        if (this.selectedId() === id) this.roster.update((roster) => roster.map((player) => player.id === playerId ? { ...player, record } : player));
      },
      error: (error) => {
        this.error.set(requestError(error, 'Impossible de modifier la présence.'));
        const selected = this.selectedId();
        if (selected === id) this.loadAttendance(id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
          next: (roster) => { if (this.selectedId() === selected) this.roster.set(roster); },
          error: () => undefined,
        });
      },
    });
  }
}
