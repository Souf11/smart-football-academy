import { Component, computed, inject, signal } from '@angular/core';
import { IonContent, IonHeader, IonTitle, IonToolbar } from '@ionic/angular/standalone';
import { firstValueFrom, forkJoin, of, tap } from 'rxjs';
import { apiError } from '../../core/api/api';
import { RequestState } from '../../core/api/request-state';
import { dateLabel, daysFrom, timeLabel } from '../../core/date';
import { CONVOCATION_LABELS, Convocation, ConvocationStatus, LineupSlot, Match } from '../../core/models/match.model';
import { Player } from '../../core/models/player.model';
import { Team } from '../../core/models/team.model';
import { SCHEDULE_LABELS } from '../../core/models/training.model';
import { AuthService } from '../../core/services/auth.service';
import { MatchService } from '../../core/services/match.service';
import { PlayerService } from '../../core/services/player.service';
import { RequestStatusComponent } from '../../shared/ui/request-status/request-status.component';
import { TeamPickerComponent } from '../../shared/ui/team-picker/team-picker.component';

@Component({
  selector: 'sfa-matches',
  standalone: true,
  imports: [IonHeader, IonToolbar, IonTitle, IonContent, RequestStatusComponent, TeamPickerComponent],
  template: `
    <ion-header class="ion-no-border"><ion-toolbar color="light"><ion-title>Matchs</ion-title></ion-toolbar></ion-header>
    <ion-content>
      <main class="grid gap-4 px-4 py-4">
        <sfa-team-picker (teamChange)="selectTeam($event)" />
        <sfa-request-status [loading]="matches.loading()" [error]="matches.error()" (retry)="load()" />
        @if (matches.value(); as items) {
          <section class="card divide-y divide-night-900/10">
            @for (item of items; track item.id) {
              <button type="button" class="flex w-full items-center justify-between gap-3 py-3 text-left"
                [attr.aria-pressed]="match()?.id === item.id" [class.text-pitch]="match()?.id === item.id" (click)="open(item)">
                <span>
                  <span class="block font-semibold">{{ item.homeTeam }} – {{ item.awayTeam }}</span>
                  <span class="text-sm">{{ dateLabel(item.startsAt) }}, {{ timeLabel(item.startsAt) }} · {{ item.venue }}</span>
                </span>
                <span class="shrink-0 text-sm">
                  @if (item.scoreHome !== null && item.scoreAway !== null) {
                    {{ item.scoreHome }} – {{ item.scoreAway }}
                  } @else { {{ scheduleLabels[item.status] }} }
                </span>
              </button>
            } @empty {
              <p class="text-sm">Aucun match du {{ dateLabel(from) }} au {{ dateLabel(until) }}.</p>
            }
          </section>
        }
        @if (match(); as item) {
          <section class="card">
            <h2 class="font-semibold">{{ item.homeTeam }} – {{ item.awayTeam }}</h2>
            <p class="text-sm">{{ item.competition }}</p>
            <sfa-request-status [loading]="details.loading()" [error]="details.error()" (retry)="open(item)" />
            @if (error(); as message) { <p class="my-2 text-sm text-red-700" role="alert">{{ message }}</p> }
            @if (details.value(); as data) {
              @if (editable() || item.convocationPublished) {
                <h3 class="mt-4 font-semibold">Convocations</h3>
                @if (editable() && !item.convocationPublished && item.status === 'SCHEDULED') {
                  <ul class="mt-2 divide-y divide-night-900/10">
                    @for (player of data.players; track player.id) {
                      <li class="py-2 text-sm">
                        <label class="flex items-center gap-2">
                          <input type="checkbox" [checked]="selectedIds().includes(player.id)" [disabled]="saving()"
                            (change)="toggle(player.id, $any($event.target).checked)" />
                          {{ player.firstName }} {{ player.lastName }}
                        </label>
                      </li>
                    } @empty { <li class="py-2 text-sm">Aucun joueur dans cette équipe.</li> }
                  </ul>
                  <div class="mt-3 flex flex-wrap gap-2">
                    <button type="button" class="btn-secondary" [disabled]="!selectedIds().length || saving()" (click)="save(item, false)">Enregistrer</button>
                    <button type="button" class="btn-primary" [disabled]="!selectedIds().length || saving()" (click)="save(item, true)">Publier</button>
                  </div>
                } @else {
                  <ul class="mt-2 divide-y divide-night-900/10">
                    @for (row of data.roster; track row.playerId) {
                      <li class="py-2 text-sm">
                        <p>{{ playerName(row.playerId, data.players) }} · {{ convocationLabels[row.status] }}</p>
                        @if (family() && item.status === 'SCHEDULED') {
                          <div class="mt-1 flex gap-2">
                            <button type="button" class="btn-secondary px-2 py-1" [disabled]="saving() || row.status === 'CONFIRMED'" (click)="respond(item, row, 'CONFIRMED')">Confirmer</button>
                            <button type="button" class="btn-secondary px-2 py-1" [disabled]="saving() || row.status === 'UNAVAILABLE'" (click)="respond(item, row, 'UNAVAILABLE')">Indisponible</button>
                          </div>
                        }
                      </li>
                    } @empty { <li class="py-2 text-sm">Aucune convocation disponible.</li> }
                  </ul>
                }
              }
              @if (data.lineup.length) {
                <h3 class="mb-2 mt-4 font-semibold">Composition {{ item.formation }}</h3>
                <div class="relative aspect-video overflow-hidden rounded-lg bg-pitch-700">
                  <svg class="absolute inset-0 h-full w-full" viewBox="0 0 100 68" preserveAspectRatio="none" aria-hidden="true">
                    <rect x="1.5" y="1.5" width="97" height="65" fill="none" stroke="white" stroke-opacity="0.4" stroke-width="0.5" />
                    <line x1="50" y1="1.5" x2="50" y2="66.5" stroke="white" stroke-opacity="0.4" stroke-width="0.5" />
                    <circle cx="50" cy="34" r="9" fill="none" stroke="white" stroke-opacity="0.4" stroke-width="0.5" />
                  </svg>
                  @for (slot of data.lineup; track slot.jerseyNumber) {
                    <span class="absolute -translate-x-1/2 -translate-y-1/2 rounded bg-white px-1.5 py-0.5 text-xs font-semibold"
                      [style.left.%]="slot.x" [style.top.%]="slot.y">{{ slot.jerseyNumber }}{{ slot.isCaptain ? ' C' : '' }}</span>
                  }
                </div>
              }
            }
          </section>
        }
      </main>
    </ion-content>
  `,
})
export class MatchesPage {
  private readonly service = inject(MatchService);
  private readonly players = inject(PlayerService);
  private readonly auth = inject(AuthService);
  readonly team = signal<Team | null>(null);
  readonly matches = new RequestState<Match[]>();
  readonly details = new RequestState<{ roster: Convocation[]; players: Player[]; lineup: LineupSlot[] }>();
  readonly match = signal<Match | null>(null);
  readonly selectedIds = signal<string[]>([]);
  readonly saving = signal(false);
  readonly error = signal<string | null>(null);
  readonly scheduleLabels = SCHEDULE_LABELS;
  readonly convocationLabels = CONVOCATION_LABELS;
  readonly editable = computed(() => this.auth.hasRole('coach', 'technical_director'));
  readonly family = computed(() => !this.editable() && this.auth.hasRole('parent', 'player'));
  readonly from = daysFrom(new Date(), -60);
  readonly until = daysFrom(new Date(), 90);
  readonly dateLabel = dateLabel;
  readonly timeLabel = timeLabel;

  selectTeam(team: Team | null): void {
    this.team.set(team);
    this.load();
  }

  load(): void {
    this.match.set(null);
    this.details.reset();
    const team = this.team();
    if (team) this.matches.load(this.service.list(team.id, this.from, this.until));
    else this.matches.reset();
  }

  open(match: Match): void {
    this.match.set(match);
    this.error.set(null);
    this.selectedIds.set([]);
    const roster = this.editable() ? this.service.roster(match.id) :
      this.family() && match.convocationPublished ? this.service.ownRoster(match.id, this.auth.currentUser()?.playerIds ?? []) : of([]);
    this.details.load(forkJoin({
      roster,
      players: this.editable() || this.family() ? this.players.list(match.teamId) : of([]),
      lineup: this.service.lineup(match.id),
    }).pipe(tap((data) => this.selectedIds.set(data.roster.map((row) => row.playerId)))));
  }

  playerName(id: string, players: Player[]): string {
    const player = players.find((row) => row.id === id);
    return player ? `${player.firstName} ${player.lastName}` : id;
  }

  toggle(id: string, selected: boolean): void {
    this.selectedIds.update((ids) => selected ? [...ids, id] : ids.filter((item) => item !== id));
  }

  async save(match: Match, publish: boolean): Promise<void> {
    if (this.saving()) return;
    this.saving.set(true);
    this.error.set(null);
    try {
      await firstValueFrom(this.service.saveRoster(match.id, this.selectedIds()));
      const updated = publish ? await firstValueFrom(this.service.publish(match.id)) : match;
      this.matches.value.update((matches) => matches?.map((row) => row.id === updated.id ? updated : row) ?? null);
      if (this.match()?.id === match.id) this.open(updated);
    } catch (error) {
      if (this.match()?.id === match.id) this.error.set(apiError(error));
    } finally {
      this.saving.set(false);
    }
  }

  async respond(match: Match, row: Convocation, status: Exclude<ConvocationStatus, 'PENDING'>): Promise<void> {
    if (this.saving()) return;
    this.saving.set(true);
    this.error.set(null);
    try {
      const response = await firstValueFrom(this.service.respond(match.id, row.playerId, status));
      if (this.match()?.id === match.id) {
        this.details.value.update((data) => data && { ...data, roster: data.roster.map((item) => item.playerId === row.playerId ? response : item) });
      }
    } catch (error) {
      if (this.match()?.id === match.id) this.error.set(apiError(error));
    } finally {
      this.saving.set(false);
    }
  }
}
