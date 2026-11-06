import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { TrainingService } from '../../core/services/training.service';
import { SessionKind } from '../../core/models/training.model';
import { PageHeaderComponent } from '../../shared/ui/page-header/page-header.component';
import { IconComponent } from '../../shared/ui/icon/icon.component';
import { AvatarComponent } from '../../shared/ui/avatar/avatar.component';

const KIND_CLASSES: Record<SessionKind, string> = {
  mine: 'bg-pitch text-white border-pitch',
  match: 'bg-amber-50 text-night-900 border-amber-200',
  other: 'bg-white text-night-900 border-night-900/10',
};

@Component({
  selector: 'sfa-trainings',
  standalone: true,
  imports: [CommonModule, RouterLink, PageHeaderComponent, IconComponent, AvatarComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sfa-page-header eyebrow="Calendrier de l'académie" title="Entraînements">
      <button type="button" (click)="training.goToPreviousWeek()" class="flex h-10 w-10 items-center justify-center rounded-xl border border-night-900/10 bg-white text-night-900/60 hover:text-night-900">
        <sfa-icon name="chevron-left" [size]="16" />
      </button>
      <span class="text-sm font-semibold text-night-900/70">{{ training.weekRangeLabel() }}</span>
      <button type="button" (click)="training.goToNextWeek()" class="flex h-10 w-10 items-center justify-center rounded-xl border border-night-900/10 bg-white text-night-900/60 hover:text-night-900">
        <sfa-icon name="chevron-right" [size]="16" />
      </button>
      <button type="button" class="btn-primary">
        <sfa-icon name="plus" [size]="16" />
        Nouvelle séance
      </button>
    </sfa-page-header>

    <div class="card">
      <div class="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-7">
        @for (day of training.weekDays(); track day.date) {
          <div>
            <button
              type="button"
              (click)="training.selectDate(day.date)"
              class="mb-2 flex w-full flex-col items-center rounded-xl py-2 text-sm font-semibold uppercase transition"
              [class]="day.date === training.selectedDate() ? 'bg-night-900 text-white' : 'bg-mist text-night-900/60'"
            >
              {{ day.label }}
              <span class="font-display text-xl font-bold normal-case leading-none">{{ day.dayNumber }}</span>
            </button>

            <div class="flex flex-col gap-2">
              @for (session of sessionsOf(day.date); track session.id) {
                <button
                  type="button"
                  (click)="training.selectDate(day.date)"
                  class="w-full rounded-xl border p-2.5 text-left text-xs transition"
                  [class]="kindClasses[session.kind]"
                >
                  <p class="font-bold">{{ session.time }}</p>
                  <p class="font-semibold">{{ session.category }} · {{ session.title }}</p>
                  <p [class]="session.kind === 'mine' ? 'text-white/75' : 'text-night-900/50'">{{ session.location }}</p>
                </button>
              } @empty {
                <p class="px-1 text-xs text-night-900/35">Aucune séance</p>
              }
            </div>
          </div>
        }
      </div>

      <div class="mt-5 flex flex-wrap items-center gap-5 border-t border-night-900/8 pt-4 text-sm text-night-900/60">
        <span class="flex items-center gap-2"><span class="h-2.5 w-2.5 rounded-full bg-pitch"></span>Mes séances</span>
        <span class="flex items-center gap-2"><span class="h-2.5 w-2.5 rounded-full bg-amber-500"></span>Match</span>
        <span class="flex items-center gap-2"><span class="h-2.5 w-2.5 rounded-full border border-night-900/30 bg-white"></span>Autres équipes</span>
      </div>
    </div>

    @if (training.selectedSession(); as session) {
      <div class="card mt-6">
        <div class="mb-5 flex flex-col gap-1 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <h2 class="font-display text-xl font-bold uppercase tracking-wide text-night-900">Présences</h2>
            <p class="text-sm text-night-900/50">{{ session.category }} · {{ session.title }} du {{ selectedDateLabel() }}, {{ session.time }}</p>
          </div>
          <p class="text-sm text-night-900/50">Les parents des absents sont alertés automatiquement.</p>
        </div>

        <div class="flex flex-col divide-y divide-night-900/6">
          @for (entry of training.attendanceRoster(); track entry.playerId) {
            <div class="flex items-center justify-between py-3">
              <div class="flex items-center gap-3">
                <sfa-avatar [initials]="entry.initials" [size]="34" />
                <p class="font-semibold text-night-900">{{ entry.playerName }}</p>
              </div>
              <label class="flex cursor-pointer items-center gap-2 text-sm text-night-900/70">
                <input
                  type="checkbox"
                  class="h-4 w-4 rounded border-night-900/25 text-pitch focus:ring-pitch"
                  [checked]="entry.present"
                  (change)="training.toggleAttendance(entry.playerId)"
                />
                Présent
              </label>
            </div>
          }
        </div>

        <div class="mt-4 flex items-center justify-between">
          <a routerLink="/joueurs" class="text-sm font-semibold text-pitch">Voir les 22 joueurs</a>
          <button type="button" class="btn-primary">Valider les présences</button>
        </div>
      </div>
    }
  `,
})
export class TrainingsComponent {
  readonly training = inject(TrainingService);
  readonly kindClasses = KIND_CLASSES;

  sessionsOf(date: string) {
    return this.training.sessionsByDay().get(date) ?? [];
  }

  readonly selectedDateLabel = computed(() => {
    const date = new Date(this.training.selectedDate());
    return date.toLocaleDateString('fr-FR', { weekday: 'long', day: 'numeric', month: 'long' });
  });
}
