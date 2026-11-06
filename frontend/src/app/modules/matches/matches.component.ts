import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { MatchService } from '../../core/services/match.service';
import { ConvocationStatus, MatchResultStatus } from '../../core/models/match.model';
import { PageHeaderComponent } from '../../shared/ui/page-header/page-header.component';
import { IconComponent } from '../../shared/ui/icon/icon.component';
import { AvatarComponent } from '../../shared/ui/avatar/avatar.component';
import { StatusPillComponent, PillTone } from '../../shared/ui/status-pill/status-pill.component';

const CONVOCATION_META: Record<ConvocationStatus, { label: string; tone: PillTone; icon: string }> = {
  confirmed: { label: 'Confirmé', tone: 'success', icon: 'check' },
  pending: { label: 'En attente', tone: 'warning', icon: 'clock' },
  unavailable: { label: 'Indisponible', tone: 'danger', icon: 'x' },
};

const RESULT_META: Record<MatchResultStatus, { label: string; tone: PillTone }> = {
  win: { label: 'Victoire', tone: 'success' },
  draw: { label: 'Nul', tone: 'warning' },
  loss: { label: 'Défaite', tone: 'danger' },
};

@Component({
  selector: 'sfa-matches',
  standalone: true,
  imports: [CommonModule, PageHeaderComponent, IconComponent, AvatarComponent, StatusPillComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sfa-page-header eyebrow="U15 · Saison 2026/27" title="Matchs">
      <button type="button" class="btn-primary">
        <sfa-icon name="plus" [size]="16" />
        Nouveau match
      </button>
    </sfa-page-header>

    <div class="flex flex-col gap-5 rounded-2xl bg-night-900 p-7 text-white shadow-card sm:flex-row sm:items-center sm:justify-between">
      <div>
        <p class="text-xs font-bold uppercase tracking-[0.15em] text-amber-600">
          Prochain match · {{ match.upcoming().competition }}
        </p>
        <h2 class="mt-2 font-display text-3xl font-extrabold uppercase sm:text-4xl">
          {{ match.upcoming().homeTeam }} <span class="text-amber-600">vs</span> {{ match.upcoming().awayTeam }}
        </h2>
        <p class="mt-2 text-white/65">{{ match.upcoming().dateLabel }} · {{ match.upcoming().venue }}</p>
      </div>
      <button type="button" (click)="match.publishConvocation()" class="btn-primary bg-amber-600 text-night-900 hover:bg-amber-700">
        {{ match.upcoming().convocationPublished ? 'Convocation publiée' : 'Publier la convocation' }}
      </button>
    </div>

    <div class="mt-6 grid grid-cols-1 gap-6 xl:grid-cols-2">
      <div class="card">
        <div class="mb-4 flex items-center justify-between">
          <h3 class="font-display text-xl font-bold uppercase tracking-wide text-night-900">Convocation</h3>
          <p class="text-sm text-night-900/50">
            {{ match.upcoming().convokedCount }} convoqués · {{ match.upcoming().noResponseCount }} sans réponse
          </p>
        </div>
        <div class="flex flex-col divide-y divide-night-900/6">
          @for (entry of match.convocations(); track entry.playerId) {
            <div class="flex items-center justify-between py-3">
              <div class="flex items-center gap-3">
                <sfa-avatar [initials]="entry.initials" [size]="34" />
                <div>
                  <p class="font-semibold text-night-900">{{ entry.playerName }}</p>
                  <p class="text-xs text-night-900/45">{{ entry.position }}</p>
                </div>
              </div>
              <sfa-status-pill
                [label]="convocationMeta[entry.status].label"
                [tone]="convocationMeta[entry.status].tone"
                [icon]="convocationMeta[entry.status].icon"
              />
            </div>
          }
        </div>
        <button type="button" (click)="match.remindPending()" class="mt-4 text-sm font-semibold text-pitch">
          Relancer les parents sans réponse
        </button>
      </div>

      <div class="card">
        <div class="mb-4 flex items-center justify-between">
          <h3 class="font-display text-xl font-bold uppercase tracking-wide text-night-900">Composition</h3>
          <span class="pill bg-night-900/5 text-night-900/60">{{ match.formation() }}</span>
        </div>

        <div class="relative overflow-hidden rounded-xl bg-gradient-to-br from-night-900 to-pitch-700" style="aspect-ratio: 16 / 11">
          <svg class="absolute inset-0 h-full w-full" viewBox="0 0 100 68" preserveAspectRatio="none">
            <rect x="1.5" y="1.5" width="97" height="65" fill="none" stroke="white" stroke-opacity="0.2" stroke-width="0.5" rx="2" />
            <line x1="50" y1="1.5" x2="50" y2="66.5" stroke="white" stroke-opacity="0.2" stroke-width="0.5" />
            <circle cx="50" cy="34" r="9" fill="none" stroke="white" stroke-opacity="0.2" stroke-width="0.5" />
            <rect x="1.5" y="17" width="14" height="34" fill="none" stroke="white" stroke-opacity="0.2" stroke-width="0.5" />
            <rect x="84.5" y="17" width="14" height="34" fill="none" stroke="white" stroke-opacity="0.2" stroke-width="0.5" />
          </svg>
          @for (slot of match.lineup(); track slot.jerseyNumber) {
            <div
              class="absolute flex h-8 w-8 -translate-x-1/2 -translate-y-1/2 items-center justify-center rounded-full text-xs font-bold shadow"
              [style.left.%]="slot.x"
              [style.top.%]="slot.y"
              [class]="slot.isGoalkeeper ? 'bg-amber-600 text-night-900' : 'bg-white text-night-900'"
            >
              {{ slot.jerseyNumber }}
            </div>
          }
        </div>

        <p class="mt-3 text-sm text-night-900/50">5 remplaçants · temps de jeu suivi par match</p>
        <button type="button" class="btn-primary mt-4 w-full">Modifier la composition</button>
      </div>
    </div>

    <div class="card mt-6">
      <h3 class="mb-4 font-display text-xl font-bold uppercase tracking-wide text-night-900">Résultats récents</h3>
      <div class="flex flex-col divide-y divide-night-900/6">
        @for (result of match.results(); track result.id) {
          <div class="flex flex-wrap items-center justify-between gap-3 py-3.5">
            <p class="w-20 text-sm text-night-900/45">{{ result.dateLabel }}</p>
            <p class="flex-1 font-semibold text-night-900">{{ result.home }} · {{ result.away }}</p>
            <p class="font-display text-xl font-bold text-night-900">{{ result.scoreHome }} - {{ result.scoreAway }}</p>
            <sfa-status-pill [label]="resultMeta[result.outcome].label" [tone]="resultMeta[result.outcome].tone" />
            <a href="javascript:void(0)" class="text-sm font-semibold text-pitch">Analyse</a>
          </div>
        }
      </div>
    </div>
  `,
})
export class MatchesComponent {
  readonly match = inject(MatchService);
  readonly convocationMeta = CONVOCATION_META;
  readonly resultMeta = RESULT_META;
}
