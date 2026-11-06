import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { IonBackButton, IonButtons, IonContent, IonHeader, IonTitle, IonToolbar } from '@ionic/angular/standalone';
import { TeamService } from '../../core/services/team.service';

@Component({
  selector: 'sfa-teams',
  standalone: true,
  imports: [CommonModule, IonHeader, IonToolbar, IonTitle, IonButtons, IonBackButton, IonContent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ion-header class="ion-no-border">
      <ion-toolbar color="light">
        <ion-buttons slot="start">
          <ion-back-button defaultHref="/tabs/plus" text=""></ion-back-button>
        </ion-buttons>
        <ion-title class="font-display text-xl font-bold uppercase">Équipes</ion-title>
      </ion-toolbar>
    </ion-header>

    <ion-content [fullscreen]="true">
      <div class="flex flex-col gap-3 px-4 py-4">
        @for (team of teamService.teams(); track team.id) {
          <div class="rounded-2xl p-5 shadow-sm" [class]="team.isOwn ? 'bg-night-900 text-white' : 'border border-night-900/5 bg-white text-night-900'">
            <div class="flex items-center gap-3">
              <div class="flex h-10 w-10 items-center justify-center rounded-xl font-display text-sm font-bold" [class]="team.isOwn ? 'bg-amber-600 text-night-900' : 'bg-night-900 text-white'">
                {{ team.category }}
              </div>
              <div class="min-w-0 flex-1">
                <p class="font-semibold">{{ team.name }}</p>
                <p class="text-sm" [class]="team.isOwn ? 'text-white/60' : 'text-night-900/50'">
                  Coach {{ team.coachName }}@if (team.isOwn) {<span> · vous</span>}
                </p>
              </div>
            </div>
            <div class="mt-4 flex items-center justify-between border-t pt-3 text-sm" [class]="team.isOwn ? 'border-white/10' : 'border-night-900/8'">
              <span [class]="team.isOwn ? 'text-white/60' : 'text-night-900/50'">{{ team.playerCount }} joueurs</span>
              <span class="font-semibold">{{ team.nextSessionLabel }}</span>
            </div>
          </div>
        }
      </div>
      <p class="px-4 pb-8 text-sm text-night-900/50">
        Chaque coach ne voit que les équipes qui lui sont rattachées. L'administrateur voit toute l'académie.
      </p>
    </ion-content>
  `,
})
export class TeamsPage {
  readonly teamService = inject(TeamService);
}
