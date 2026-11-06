import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { IonCheckbox, IonContent, IonHeader, IonIcon, IonTitle, IonToolbar } from '@ionic/angular/standalone';
import { TrainingService } from '../../core/services/training.service';
import { SessionKind } from '../../core/models/training.model';
import { AvatarComponent } from '../../shared/ui/avatar/avatar.component';

const KIND_CLASSES: Record<SessionKind, string> = {
  mine: 'bg-pitch text-white border-pitch',
  match: 'bg-amber-50 text-night-900 border-amber-200',
  other: 'bg-white text-night-900 border-night-900/10',
};

@Component({
  selector: 'sfa-trainings',
  standalone: true,
  imports: [CommonModule, RouterLink, IonHeader, IonToolbar, IonTitle, IonContent, IonIcon, IonCheckbox, AvatarComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ion-header class="ion-no-border">
      <ion-toolbar color="light">
        <ion-title class="font-display text-xl font-bold uppercase">Entraînements</ion-title>
      </ion-toolbar>
    </ion-header>

    <ion-content [fullscreen]="true">
      <div class="flex items-center justify-between px-4 pt-3">
        <button type="button" (click)="training.goToPreviousWeek()" class="flex h-9 w-9 items-center justify-center rounded-xl border border-night-900/10 bg-white text-night-900/60">
          <ion-icon name="chevron-back-outline" class="text-base" />
        </button>
        <span class="text-sm font-semibold text-night-900/70">{{ training.weekRangeLabel() }}</span>
        <button type="button" (click)="training.goToNextWeek()" class="flex h-9 w-9 items-center justify-center rounded-xl border border-night-900/10 bg-white text-night-900/60">
          <ion-icon name="chevron-forward-outline" class="text-base" />
        </button>
      </div>

      <div class="flex gap-2 overflow-x-auto px-4 py-3">
        @for (day of training.weekDays(); track day.date) {
          <button
            type="button"
            (click)="training.selectDate(day.date)"
            class="flex w-14 shrink-0 flex-col items-center rounded-xl py-2 text-xs font-semibold uppercase transition"
            [class]="day.date === training.selectedDate() ? 'bg-night-900 text-white' : 'bg-white border border-night-900/10 text-night-900/60'"
          >
            {{ day.label }}
            <span class="font-display text-lg font-bold normal-case leading-none">{{ day.dayNumber }}</span>
          </button>
        }
      </div>

      <div class="flex flex-col gap-2 px-4">
        @for (session of sessionsOfSelectedDay(); track session.id) {
          <div class="rounded-xl border p-3.5 text-sm" [class]="kindClasses[session.kind]">
            <p class="font-bold">{{ session.time }}</p>
            <p class="font-semibold">{{ session.category }} · {{ session.title }}</p>
            <p [class]="session.kind === 'mine' ? 'text-white/75' : 'text-night-900/50'">{{ session.location }}</p>
          </div>
        } @empty {
          <p class="py-6 text-center text-sm text-night-900/40">Aucune séance ce jour.</p>
        }
      </div>

      @if (training.selectedSession(); as session) {
        <div class="card mx-4 mt-5 mb-8">
          <h2 class="font-display text-lg font-bold uppercase tracking-wide text-night-900">Présences</h2>
          <p class="mt-0.5 text-xs text-night-900/50">{{ session.category }} · {{ selectedDateLabel() }}, {{ session.time }}</p>

          <div class="mt-3 flex flex-col divide-y divide-night-900/6">
            @for (entry of training.attendanceRoster(); track entry.playerId) {
              <div class="flex items-center justify-between py-2.5">
                <div class="flex items-center gap-3">
                  <sfa-avatar [initials]="entry.initials" [size]="32" />
                  <p class="text-sm font-semibold text-night-900">{{ entry.playerName }}</p>
                </div>
                <ion-checkbox [checked]="entry.present" (ionChange)="training.toggleAttendance(entry.playerId)" color="success" />
              </div>
            }
          </div>

          <div class="mt-4 flex items-center justify-between">
            <a routerLink="/tabs/joueurs" class="text-sm font-semibold text-pitch">Voir les 22 joueurs</a>
            <button type="button" class="btn-primary px-4 py-2.5 text-sm">Valider</button>
          </div>
        </div>
      }
    </ion-content>
  `,
})
export class TrainingsPage {
  readonly training = inject(TrainingService);
  readonly kindClasses = KIND_CLASSES;

  readonly sessionsOfSelectedDay = computed(() => this.training.sessionsByDay().get(this.training.selectedDate()) ?? []);

  readonly selectedDateLabel = computed(() => {
    const date = new Date(this.training.selectedDate());
    return date.toLocaleDateString('fr-FR', { weekday: 'long', day: 'numeric', month: 'long' });
  });
}
