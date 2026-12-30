import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, effect, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Player } from '../../core/models/player.model';
import { VideoReport } from '../../core/models/video-analysis.model';
import { HeatmapPitchComponent } from '../../shared/ui/heatmap-pitch/heatmap-pitch.component';
import { formatNumber } from './format-number';

export interface Identity { player: Player; jersey: number }

@Component({
  selector: 'sfa-player-report',
  standalone: true,
  imports: [DatePipe, FormsModule, HeatmapPitchComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (report(); as item) {
      <div class="flex items-center gap-4">
        @if (item.stats.thumbnail) {
          <img class="h-20 w-20 rounded-xl object-cover" [src]="'data:image/jpeg;base64,' + item.stats.thumbnail" alt="Joueur tel qu’il apparaît dans la vidéo" />
        }
        <div class="min-w-0">
          <h2 class="truncate font-display text-2xl font-bold">{{ item.stats.playerName }}</h2>
          <p class="text-sm text-night-900/70">
            @if (item.identificationValidated) { N° {{ item.stats.jerseyNumber }} · }
            {{ item.reviewedByCoach ? 'Rapport publié' : item.identificationValidated ? 'Prêt à publier' : 'Joueur à identifier' }}
          </p>
          <p class="text-sm text-night-900/70">{{ item.matchLabel }}, {{ item.completedAt | date:'dd/MM/yyyy' }}</p>
        </div>
      </div>

      @if (canReview() && !item.reviewedByCoach) {
        <form class="mt-5 rounded-xl bg-mist p-4" #form="ngForm" (ngSubmit)="submit()">
          <div class="grid grid-cols-[1fr_5.5rem] gap-2">
            <label class="text-sm font-semibold">Qui est ce joueur ?
              <select class="input-field mt-1 !px-3 !py-2" name="player" [ngModel]="playerId()" (ngModelChange)="choose($event)" required>
                <option value="" disabled>Choisir</option>
                @for (player of players(); track player.id) {
                  <option [value]="player.id" [disabled]="taken().has(player.id) && player.id !== item.stats.playerId">{{ player.firstName }} {{ player.lastName }}{{ taken().has(player.id) && player.id !== item.stats.playerId ? ' (déjà associé)' : '' }}</option>
                }
              </select>
            </label>
            <label class="text-sm font-semibold">Numéro
              <input class="input-field mt-1 !px-3 !py-2" type="number" name="jersey" min="1" max="99" [ngModel]="jersey()" (ngModelChange)="jersey.set($event)" required />
            </label>
          </div>
          <div class="mt-3 flex flex-wrap gap-2">
            <button type="submit" [class]="item.identificationValidated ? 'btn-secondary !py-2' : 'btn-primary !py-2'" [disabled]="busy() || form.invalid">
              {{ item.identificationValidated ? 'Corriger' : 'Valider l’identité' }}
            </button>
            @if (item.identificationValidated) {
              <button type="button" class="btn-primary !py-2" [disabled]="busy()" (click)="publish.emit(item)">Publier pour la famille</button>
            }
          </div>
        </form>
      }

      @if (item.stats.distanceKm !== null) {
        <dl class="mt-6 grid grid-cols-2 gap-x-6 gap-y-4 sm:grid-cols-3">
          <div><dt class="text-sm text-night-900/70">Distance</dt><dd class="font-display text-3xl font-bold tabular-nums">
            @if (item.stats.distanceKm < 1) { {{ format(item.stats.distanceKm * 1000) }} <span class="text-lg">m</span> }
            @else { {{ format(item.stats.distanceKm, 2) }} <span class="text-lg">km</span> }
          </dd></div>
          <div><dt class="text-sm text-night-900/70">Vitesse maximale</dt><dd class="font-display text-3xl font-bold tabular-nums">{{ format(item.stats.topSpeedKmh, 1) }} <span class="text-lg">km/h</span></dd></div>
          @if (item.stats.avgSpeedKmh !== null) {
            <div><dt class="text-sm text-night-900/70">Vitesse moyenne</dt><dd class="font-display text-3xl font-bold tabular-nums">{{ format(item.stats.avgSpeedKmh, 1) }} <span class="text-lg">km/h</span></dd></div>
          }
          <div><dt class="text-sm text-night-900/70">Sprints</dt><dd class="font-display text-3xl font-bold tabular-nums">{{ item.stats.sprints }}</dd></div>
          @if (item.stats.highIntensityKm !== null) {
            <div><dt class="text-sm text-night-900/70">Course intense</dt><dd class="font-display text-3xl font-bold tabular-nums">{{ format(item.stats.highIntensityKm * 1000) }} <span class="text-lg">m</span></dd></div>
          }
          @if (item.stats.teamPossessionPct !== null) {
            <div><dt class="text-sm text-night-900/70">Possession de l’équipe</dt><dd class="font-display text-3xl font-bold tabular-nums">{{ format(item.stats.teamPossessionPct) }} <span class="text-lg">%</span></dd></div>
          }
        </dl>
      } @else {
        <div class="mt-6 rounded-xl bg-amber-50 p-4 text-sm">
          <p class="font-semibold">Distances et vitesses non mesurées</p>
          <p class="mt-1">Le terrain n’a pas été repéré sur cette vidéo.</p>
          @if (canCalibrate()) { <button type="button" class="btn-secondary mt-3 !py-2" (click)="calibrate.emit()">Repérer le terrain</button> }
        </div>
      }

      @if (item.calibrated !== false && item.stats.heatZones.length) {
        <h3 class="mb-2 mt-6 font-semibold">Zones occupées</h3>
        <sfa-heatmap-pitch [zones]="item.stats.heatZones" />
      }

      <p class="mt-4 text-sm text-night-900/70">
        @if (item.stats.observedSeconds !== null) { Joueur suivi pendant {{ duration(item.stats.observedSeconds) }}. }
        Fiabilité du suivi : {{ item.stats.confidence >= 0.65 ? 'bonne' : item.stats.confidence >= 0.45 ? 'moyenne' : 'faible' }}.
        @if (item.stats.passes === null) { Les passes et les tirs ne sont pas mesurés. }
        @else { Passes : {{ item.stats.passes }}. }
      </p>
      <button type="button" class="btn-secondary mt-4 !py-2" [disabled]="busy()" (click)="export.emit(item)">Exporter en PDF</button>
    }
  `,
})
export class PlayerReportComponent {
  readonly report = input.required<VideoReport>();
  readonly players = input<Player[]>([]);
  readonly taken = input<ReadonlySet<string>>(new Set());
  readonly canReview = input(false);
  readonly canCalibrate = input(false);
  readonly busy = input(false);
  readonly identify = output<Identity>();
  readonly publish = output<VideoReport>();
  readonly export = output<VideoReport>();
  readonly calibrate = output<void>();

  readonly format = formatNumber;
  readonly playerId = signal('');
  readonly jersey = signal<number | null>(null);

  constructor() {
    effect(() => {
      const { identificationValidated, stats } = this.report();
      this.playerId.set(identificationValidated ? stats.playerId : '');
      this.jersey.set(identificationValidated ? stats.jerseyNumber : null);
    }, { allowSignalWrites: true });
  }

  choose(id: string): void {
    this.playerId.set(id);
    this.jersey.set(this.players().find((player) => player.id === id)?.jerseyNumber ?? this.jersey());
  }

  submit(): void {
    const player = this.players().find((item) => item.id === this.playerId());
    const jersey = this.jersey();
    if (player && jersey !== null) this.identify.emit({ player, jersey });
  }

  duration(seconds: number): string {
    return seconds < 90 ? `${Math.round(seconds)} s` : `${Math.round(seconds / 60)} min`;
  }
}
