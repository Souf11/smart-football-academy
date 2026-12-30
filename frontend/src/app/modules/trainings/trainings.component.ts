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
import { NoticeComponent } from '../../shared/ui/notice/notice.component';
import { LoadingComponent } from '../../shared/ui/loading/loading.component';
import { StatusPillComponent, PillTone } from '../../shared/ui/status-pill/status-pill.component';
import { IconComponent } from '../../shared/ui/icon/icon.component';
import { PageHeaderComponent } from '../../shared/ui/page-header/page-header.component';

const ATTENDANCE_LABELS: Record<AttendanceStatus, string> = {
  PRESENT: 'Présent', ABSENT: 'Absent', LATE: 'En retard', INJURED: 'Blessé',
};

const SESSION_LABELS: Record<SessionStatus, string> = {
  SCHEDULED: 'Planifiée', COMPLETED: 'Terminée', CANCELLED: 'Annulée',
};

const SESSION_TONES: Record<SessionStatus, PillTone> = { SCHEDULED: 'info', COMPLETED: 'success', CANCELLED: 'neutral' };
const ATTENDANCE_TONES: Record<AttendanceStatus, PillTone> = { PRESENT: 'success', ABSENT: 'danger', LATE: 'warning', INJURED: 'neutral' };
const ATTENDANCE_COLOURS: Record<AttendanceStatus, string> = {
  PRESENT: 'bg-pitch text-white', ABSENT: 'bg-rose-700 text-white', LATE: 'bg-amber text-night-900', INJURED: 'bg-night-900 text-white',
};

function shiftDay(date: Date, by: number): Date {
  const copy = new Date(date);
  copy.setDate(copy.getDate() + by);
  return copy;
}

@Component({
  selector: 'sfa-trainings',
  standalone: true,
  imports: [DatePipe, FormsModule, PageHeaderComponent, RouterLink, NoticeComponent, LoadingComponent, StatusPillComponent, IconComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sfa-page-header title="Entraînements">
      @if (canEdit()) {
        <button type="button" class="btn-primary" [disabled]="!teamId() || loading() || busy()" (click)="openNew()">
          <sfa-icon name="plus" [size]="16" /> Nouvelle séance
        </button>
      }
    </sfa-page-header>

    <div class="toolbar justify-between">
      <label class="field">Équipe
        <select class="input-field min-w-48" [ngModel]="teamId()" (ngModelChange)="chooseTeam($event)">
          <option value="" disabled>Choisir une équipe</option>
          @for (team of teams.teams(); track team.id) {
            <option [value]="team.id">{{ team.name }}</option>
          }
        </select>
      </label>
      <div class="flex items-center gap-1">
        <button type="button" class="btn-secondary btn-icon" aria-label="Semaine précédente" (click)="shiftWeek(-7)"><sfa-icon name="chevron-left" [size]="18" /></button>
        <span class="min-w-44 text-center text-sm font-semibold tabular-nums">{{ weekStart() | date:'d MMM' }} – {{ weekEnd() | date:'d MMM yyyy' }}</span>
        <button type="button" class="btn-secondary btn-icon" aria-label="Semaine suivante" (click)="shiftWeek(7)"><sfa-icon name="chevron-right" [size]="18" /></button>
      </div>
    </div>

    <sfa-notice [message]="error()" />
    @if (createOpen()) {
      <form class="card mb-4 grid gap-3 sm:grid-cols-2" #newSession="ngForm" (ngSubmit)="create()">
        <label class="field">Titre<input class="input-field" name="title" [(ngModel)]="draft.title" maxlength="160" required /></label>
        <label class="field">Lieu<input class="input-field" name="location" [(ngModel)]="draft.location" maxlength="200" required /></label>
        <label class="field">Début<input class="input-field" type="datetime-local" name="startsAt" [(ngModel)]="draft.startsAt" required /></label>
        <label class="field">Fin<input class="input-field" type="datetime-local" name="endsAt" [(ngModel)]="draft.endsAt" required /></label>
        <div class="flex flex-wrap gap-2">
          <button class="btn-primary" [disabled]="newSession.invalid || busy() || loading()" type="submit">{{ editing() ? 'Enregistrer la séance' : 'Créer la séance' }}</button>
          <button class="btn-secondary" [disabled]="busy()" type="button" (click)="createOpen.set(false)">Fermer</button>
        </div>
      </form>
    }

    <section class="panel" aria-label="Calendrier hebdomadaire">
      @if (loading() || teamsLoading()) { <div class="p-5"><sfa-loading label="Chargement des séances…" /></div> }
      @else if (!teamId()) { <p class="empty">Aucune équipe disponible.</p> }
      @else {
        <div class="divide-y lg:grid lg:min-h-48 lg:grid-cols-7 lg:divide-x lg:divide-y-0">
          @for (day of days(); track day.key) {
            <div class="flex min-w-0 gap-3 px-4 py-3 lg:block lg:p-0">
              <h2 class="flex w-14 shrink-0 flex-col font-sans text-sm font-medium tracking-normal lg:mb-2 lg:w-auto lg:flex-row lg:items-center lg:justify-between lg:border-b lg:bg-mist/60 lg:px-3 lg:py-2"
                [attr.aria-current]="day.key === today ? 'date' : null">
                <span class="text-night-900/70">{{ day.date | date:'EEE' }}</span>
                <span class="flex h-7 w-7 items-center justify-center rounded-full tabular-nums" [class]="day.key === today ? 'bg-pitch font-semibold text-white' : ''">{{ day.date | date:'d' }}</span>
              </h2>
              <div class="min-w-0 flex-1 space-y-2 lg:px-2 lg:pb-3">
                @for (session of sessionsByDay().get(day.key) ?? []; track session.id) {
                  <button class="block w-full rounded-lg border px-2.5 py-2 text-left text-sm leading-snug transition-colors" type="button"
                          [class]="selectedId() === session.id ? 'border-pitch bg-pitch-50 ring-1 ring-pitch' : 'hover:border-night-900/35 hover:bg-mist'"
                          [attr.aria-pressed]="selectedId() === session.id" (click)="selectSession(session.id)">
                    <span class="block text-xs tabular-nums text-night-900/70">{{ session.startsAt | date:'HH:mm' }}</span>
                    <span class="block break-words font-semibold" [class.line-through]="session.status === 'CANCELLED'">{{ session.title }}</span>
                    <span class="block text-xs text-night-900/70">{{ session.location }}</span>
                    @if (session.status !== 'SCHEDULED') { <sfa-status-pill class="mt-1.5 block" [label]="sessionLabels[session.status]" [tone]="sessionTones[session.status]" /> }
                  </button>
                }
                @for (match of matchesByDay().get(day.key) ?? []; track match.id) {
                  <a class="block rounded-lg bg-amber-100 px-2.5 py-2 text-sm leading-snug transition-colors hover:bg-amber-200" routerLink="/matchs"
                     [queryParams]="{ teamId: match.teamId, matchId: match.id, year: dateYear(match.startsAt) }">
                    <span class="block text-xs tabular-nums">Match, {{ match.startsAt | date:'HH:mm' }}</span>
                    <span class="block break-words font-semibold">{{ match.homeTeam }} – {{ match.awayTeam }}</span>
                    <span class="block text-xs">{{ match.venue }}</span>
                  </a>
                }
                @if (!sessionsByDay().get(day.key)?.length && !matchesByDay().get(day.key)?.length) {
                  <p class="py-1 text-sm text-night-900/70 lg:sr-only">Aucune activité</p>
                }
              </div>
            </div>
          }
        </div>
      }
    </section>

    @if (selectedSession(); as session) {
      <section class="panel mt-5">
        <div class="panel-head !py-4">
          <div>
            <div class="flex flex-wrap items-center gap-x-3 gap-y-1">
              <h2 class="section-title">{{ session.title }}</h2>
              <sfa-status-pill [label]="sessionLabels[session.status]" [tone]="sessionTones[session.status]" />
            </div>
            <p class="muted mt-0.5">{{ session.startsAt | date:'EEEE d MMMM, HH:mm' }} – {{ session.endsAt | date:'HH:mm' }}, {{ session.location }}</p>
          </div>
          <div class="flex flex-wrap gap-2">
            @if (canReadAllAttendance()) {
              <button type="button" class="btn-secondary btn-sm" [disabled]="busy()" (click)="exportAttendance(session.id)"><sfa-icon name="download" [size]="16" /> Exporter les présences</button>
            }
            @if (canEdit() && session.status === 'SCHEDULED') {
              <button type="button" class="btn-secondary btn-sm" [disabled]="busy()" (click)="openEdit(session)">Modifier</button>
              <button type="button" class="btn-danger btn-sm" [disabled]="busy()" (click)="setStatus(session, 'CANCELLED')">Annuler la séance</button>
              <button type="button" class="btn-primary btn-sm" [disabled]="busy()" (click)="setStatus(session, 'COMPLETED')">Terminer</button>
            }
          </div>
        </div>

        <div class="flex flex-wrap items-baseline justify-between gap-2 px-5 pb-2 pt-4">
          <h3 class="section-title !text-lg">Présences</h3>
          @if (roster().length) { <p class="muted tabular-nums">{{ markedCount() }} sur {{ roster().length }} renseignées</p> }
        </div>
        @if (attendanceLoading()) { <div class="px-5 pb-5"><sfa-loading label="Chargement des présences…" /></div> }
        @else {
          <ul class="divide-y">
            @for (player of roster(); track player.id) {
              <li class="flex flex-wrap items-center justify-between gap-x-4 gap-y-2 px-5 py-2 text-sm">
                <span class="font-medium">{{ player.name }}</span>
                @if (canEdit() && session.status === 'SCHEDULED') {
                  <span class="flex w-full gap-1 rounded-lg bg-mist p-1 sm:w-auto" role="group" [attr.aria-label]="'Présence de ' + player.name">
                    @for (status of attendanceStatuses; track status) {
                      <button type="button" class="h-9 flex-1 whitespace-nowrap rounded-md px-2 text-[13px] font-semibold transition-colors disabled:opacity-60 sm:h-8 sm:px-3"
                        [class]="player.record?.status === status ? attendanceColours[status] : 'text-night-900/75 hover:bg-white'"
                        [attr.aria-pressed]="player.record?.status === status" [disabled]="attendanceBusy().has(player.id)"
                        (click)="player.record?.status !== status && markAttendance(session.id, player.id, status, player.record)">{{ attendanceLabels[status] }}</button>
                    }
                  </span>
                } @else if (player.record) {
                  <sfa-status-pill [label]="attendanceLabels[player.record.status]" [tone]="attendanceTones[player.record.status]" />
                } @else { <span class="text-night-900/70">Non renseigné</span> }
              </li>
            } @empty { <li class="empty">Aucune présence à afficher.</li> }
          </ul>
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
  readonly teamsLoading = signal(true);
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
  readonly sessionTones = SESSION_TONES;
  readonly attendanceTones = ATTENDANCE_TONES;
  readonly attendanceColours = ATTENDANCE_COLOURS;
  readonly today = localDate();
  readonly canEdit = computed(() => this.hasRole('technical_director', 'coach'));
  readonly canReadAllAttendance = computed(() => this.hasRole('admin', 'technical_director', 'coach', 'medical'));
  readonly sessions = signal<TrainingSession[]>([]);
  readonly matches = signal<MatchFixture[]>([]);
  readonly roster = signal<{ id: string; name: string; record?: AttendanceEntry }[]>([]);
  readonly markedCount = computed(() => this.roster().filter((player) => player.record).length);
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
    this.teams.list().pipe(finalize(() => this.teamsLoading.set(false)), takeUntilDestroyed(this.destroyRef)).subscribe({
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
