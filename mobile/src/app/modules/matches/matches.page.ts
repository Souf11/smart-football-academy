import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { IonContent, IonHeader, IonIcon, IonTitle, IonToolbar } from '@ionic/angular/standalone';
import { MatchService } from '../../core/services/match.service';
import { ConvocationStatus, MatchResultStatus } from '../../core/models/match.model';
import { AvatarComponent } from '../../shared/ui/avatar/avatar.component';

const CONVOCATION_META: Record<ConvocationStatus, { label: string; tone: string; icon: string }> = {
  confirmed: { label: 'Confirmé', tone: 'bg-pitch-50 text-pitch-700', icon: 'checkmark-outline' },
  pending: { label: 'En attente', tone: 'bg-amber-50 text-amber-700', icon: 'time-outline' },
  unavailable: { label: 'Indispo.', tone: 'bg-rose-50 text-rose-600', icon: 'close-outline' },
};

const RESULT_META: Record<MatchResultStatus, { label: string; tone: string }> = {
  win: { label: 'Victoire', tone: 'bg-pitch-50 text-pitch-700' },
  draw: { label: 'Nul', tone: 'bg-amber-50 text-amber-700' },
  loss: { label: 'Défaite', tone: 'bg-rose-50 text-rose-600' },
};

@Component({
  selector: 'sfa-matches',
  standalone: true,
  imports: [CommonModule, IonHeader, IonToolbar, IonTitle, IonContent, IonIcon, AvatarComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ion-header class="ion-no-border">
      <ion-toolbar color="light">
        <ion-title class="font-display text-xl font-bold uppercase">Matchs</ion-title>
      </ion-toolbar>
    </ion-header>

    <ion-content [fullscreen]="true">
      <div class="flex flex-col gap-4 px-4 py-4">
        <div class="rounded-2xl bg-night-900 p-5 text-white shadow-sm">
          <p class="text-xs font-bold uppercase tracking-[0.15em] text-amber-600">{{ match.upcoming().competition }}</p>
          <h2 class="mt-1.5 font-display text-2xl font-extrabold uppercase">
            {{ match.upcoming().homeTeam }} <span class="text-amber-600">vs</span> {{ match.upcoming().awayTeam }}
          </h2>
          <p class="mt-1.5 text-sm text-white/65">{{ match.upcoming().dateLabel }}</p>
          <button type="button" (click)="match.publishConvocation()" class="btn-primary mt-4 w-full bg-amber-600 text-night-900 active:bg-amber-700">
            {{ match.upcoming().convocationPublished ? 'Convocation publiée' : 'Publier la convocation' }}
          </button>
        </div>

        <div class="card">
          <div class="mb-3 flex items-center justify-between">
            <h3 class="font-display text-lg font-bold uppercase tracking-wide text-night-900">Convocation</h3>
            <p class="text-xs text-night-900/50">{{ match.upcoming().convokedCount }} · {{ match.upcoming().noResponseCount }} sans réponse</p>
          </div>
          <div class="flex flex-col divide-y divide-night-900/6">
            @for (entry of match.convocations(); track entry.playerId) {
              <div class="flex items-center justify-between py-2.5">
                <div class="flex items-center gap-2.5">
                  <sfa-avatar [initials]="entry.initials" [size]="32" />
                  <div>
                    <p class="text-sm font-semibold text-night-900">{{ entry.playerName }}</p>
                    <p class="text-xs text-night-900/45">{{ entry.position }}</p>
                  </div>
                </div>
                <span class="shrink-0 rounded-full px-2.5 py-1 text-[11px] font-semibold" [class]="convocationMeta[entry.status].tone">
                  {{ convocationMeta[entry.status].label }}
                </span>
              </div>
            }
          </div>
          <button type="button" (click)="match.remindPending()" class="mt-3 text-sm font-semibold text-pitch">
            Relancer les parents sans réponse
          </button>
        </div>

        <div class="card">
          <div class="mb-3 flex items-center justify-between">
            <h3 class="font-display text-lg font-bold uppercase tracking-wide text-night-900">Composition</h3>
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
                class="absolute flex h-7 w-7 -translate-x-1/2 -translate-y-1/2 items-center justify-center rounded-full text-[11px] font-bold shadow"
                [style.left.%]="slot.x"
                [style.top.%]="slot.y"
                [class]="slot.isGoalkeeper ? 'bg-amber-600 text-night-900' : 'bg-white text-night-900'"
              >
                {{ slot.jerseyNumber }}
              </div>
            }
          </div>
          <button type="button" class="btn-primary mt-3 w-full">Modifier la composition</button>
        </div>

        <div class="card">
          <h3 class="mb-3 font-display text-lg font-bold uppercase tracking-wide text-night-900">Résultats récents</h3>
          <div class="flex flex-col divide-y divide-night-900/6">
            @for (result of match.results(); track result.id) {
              <div class="flex items-center justify-between gap-2 py-3">
                <div class="min-w-0 flex-1">
                  <p class="truncate text-sm font-semibold text-night-900">{{ result.home }} · {{ result.away }}</p>
                  <p class="text-xs text-night-900/45">{{ result.dateLabel }}</p>
                </div>
                <p class="font-display text-lg font-bold text-night-900">{{ result.scoreHome }}-{{ result.scoreAway }}</p>
                <span class="shrink-0 rounded-full px-2.5 py-1 text-[11px] font-semibold" [class]="resultMeta[result.outcome].tone">
                  {{ resultMeta[result.outcome].label }}
                </span>
              </div>
            }
          </div>
        </div>
      </div>
    </ion-content>
  `,
})
export class MatchesPage {
  readonly match = inject(MatchService);
  readonly convocationMeta = CONVOCATION_META;
  readonly resultMeta = RESULT_META;
}
