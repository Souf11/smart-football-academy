import { Component, computed, inject, signal } from '@angular/core';
import { IonContent, IonHeader, IonTitle, IonToolbar } from '@ionic/angular/standalone';
import { firstValueFrom } from 'rxjs';
import { apiError } from '../../core/api/api';
import { RequestState } from '../../core/api/request-state';
import { dateLabel, daysFrom, monday, timeLabel } from '../../core/date';
import { Player } from '../../core/models/player.model';
import { Team } from '../../core/models/team.model';
import { ATTENDANCE_LABELS, AttendanceEntry, AttendanceStatus, SCHEDULE_LABELS, TrainingSession } from '../../core/models/training.model';
import { AuthService } from '../../core/services/auth.service';
import { TrainingService } from '../../core/services/training.service';
import { RequestStatusComponent } from '../../shared/ui/request-status/request-status.component';
import { TeamPickerComponent } from '../../shared/ui/team-picker/team-picker.component';

@Component({
  selector: 'sfa-trainings',
  standalone: true,
  imports: [IonHeader, IonToolbar, IonTitle, IonContent, RequestStatusComponent, TeamPickerComponent],
  template: `
    <ion-header class="ion-no-border"><ion-toolbar color="light"><ion-title>Séances</ion-title></ion-toolbar></ion-header>
    <ion-content>
      <main class="grid gap-4 px-4 py-4">
        <sfa-team-picker (teamChange)="selectTeam($event)" />
        @if (team()) {
          <section class="card">
            <div class="flex items-center justify-between gap-3">
              <button type="button" class="btn-secondary px-2.5 py-1.5" aria-label="Semaine précédente" (click)="moveWeek(-7)">‹</button>
              <h2 class="text-center text-sm font-semibold">{{ dateLabel(week()) }} – {{ dateLabel(daysFrom(week(), 6)) }}</h2>
              <button type="button" class="btn-secondary px-2.5 py-1.5" aria-label="Semaine suivante" (click)="moveWeek(7)">›</button>
            </div>
            <sfa-request-status [loading]="sessions.loading()" [error]="sessions.error()" (retry)="load()" />
            @if (sessions.value(); as items) {
              <ul class="mt-3 divide-y divide-night-900/10">
                @for (item of items; track item.id) {
                  <li>
                    <button type="button" class="block w-full py-3 text-left" [attr.aria-pressed]="selected()?.id === item.id"
                      [class.text-pitch]="selected()?.id === item.id" (click)="selectSession(item)">
                      <span class="block font-semibold">{{ item.title }}</span>
                      <span class="text-sm">{{ dateLabel(item.startsAt) }}, {{ timeLabel(item.startsAt) }} · {{ item.location }} · {{ statuses[item.status] }}</span>
                    </button>
                  </li>
                } @empty {
                  <li class="py-3 text-sm">Aucune séance cette semaine.</li>
                }
              </ul>
            }
          </section>
        }
        @if (selected(); as session) {
          <section class="card">
            <h2 class="font-semibold">Présences · {{ session.title }}</h2>
            <sfa-request-status [loading]="attendance.loading()" [error]="attendance.error()" (retry)="selectSession(session)" />
            @if (writeError(); as error) { <p class="my-2 text-sm text-red-700" role="alert">{{ error }}</p> }
            @if (attendance.value()) {
              <ul class="mt-2 divide-y divide-night-900/10">
                @for (row of attendanceRows(); track row.player.id) {
                  <li class="flex items-center justify-between gap-3 py-2 text-sm">
                    <span>{{ row.player.firstName }} {{ row.player.lastName }}</span>
                    @if (editable() && session.status !== 'CANCELLED') {
                      <select class="rounded-lg border border-night-900/20 bg-white p-2" aria-label="Statut de présence"
                        [disabled]="saving()" [value]="row.entry?.status ?? ''" (change)="record(row.player, $any($event.target))">
                        <option value="" [selected]="!row.entry" disabled>Non renseigné</option>
                        @for (option of attendanceStatuses; track option) {
                          <option [value]="option" [selected]="row.entry?.status === option">{{ attendanceLabels[option] }}</option>
                        }
                      </select>
                    } @else {
                      <span>{{ row.entry ? attendanceLabels[row.entry.status] : 'Non renseigné' }}</span>
                    }
                  </li>
                } @empty {
                  <li class="py-3 text-sm">Aucun joueur disponible pour cette séance.</li>
                }
              </ul>
            }
          </section>
        }
      </main>
    </ion-content>
  `,
})
export class TrainingsPage {
  private readonly service = inject(TrainingService);
  private readonly auth = inject(AuthService);
  readonly team = signal<Team | null>(null);
  readonly week = signal(monday(new Date()));
  readonly selected = signal<TrainingSession | null>(null);
  readonly sessions = new RequestState<TrainingSession[]>();
  readonly attendance = new RequestState<{ entries: (AttendanceEntry | null)[]; players: Player[] }>();
  readonly statuses = SCHEDULE_LABELS;
  readonly attendanceLabels = ATTENDANCE_LABELS;
  readonly attendanceStatuses = Object.keys(ATTENDANCE_LABELS) as AttendanceStatus[];
  readonly editable = computed(() => this.auth.hasRole('coach', 'technical_director'));
  readonly dateLabel = dateLabel;
  readonly daysFrom = daysFrom;
  readonly timeLabel = timeLabel;
  readonly saving = signal(false);
  readonly writeError = signal<string | null>(null);

  readonly attendanceRows = computed(() => {
    const data = this.attendance.value();
    const entries = new Map(data?.entries.map((item) => [item?.playerId, item]));
    return (data?.players ?? []).map((player) => ({ player, entry: entries.get(player.id) ?? undefined }));
  });

  selectTeam(team: Team | null): void {
    this.team.set(team);
    this.load();
  }

  moveWeek(days: number): void {
    this.week.update((week) => daysFrom(week, days));
    this.load();
  }

  load(): void {
    this.selected.set(null);
    this.attendance.reset();
    const team = this.team();
    if (team) this.sessions.load(this.service.list(team.id, this.week(), daysFrom(this.week(), 7)));
    else this.sessions.reset();
  }

  selectSession(session: TrainingSession): void {
    this.selected.set(session);
    this.writeError.set(null);
    this.attendance.load(this.service.attendance(session));
  }

  async record(player: Player, control: HTMLSelectElement): Promise<void> {
    const session = this.selected();
    const active = this.attendance.value();
    if (!session || !active || this.saving()) return;
    const entry = active.entries.find((row) => row?.playerId === player.id) ?? undefined;
    const status = control.value as AttendanceStatus;
    this.saving.set(true);
    this.writeError.set(null);
    try {
      const result = await firstValueFrom(this.service.record(session.id, player.id, status, entry));
      if (this.selected()?.id === session.id) {
        this.attendance.value.set({ ...active, entries: [...active.entries.filter((row) => row?.playerId !== player.id), result] });
      }
    } catch (error) {
      control.value = entry?.status ?? '';
      if (this.selected()?.id === session.id) this.writeError.set(apiError(error));
    } finally {
      this.saving.set(false);
    }
  }
}
