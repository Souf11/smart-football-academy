import { Component, inject } from '@angular/core';
import { IonBackButton, IonButtons, IonContent, IonHeader, IonTitle, IonToolbar } from '@ionic/angular/standalone';
import { RequestState } from '../../core/api/request-state';
import { Team } from '../../core/models/team.model';
import { TeamService } from '../../core/services/team.service';
import { AuthService } from '../../core/services/auth.service';
import { RequestStatusComponent } from '../../shared/ui/request-status/request-status.component';

@Component({
  selector: 'sfa-teams',
  standalone: true,
  imports: [IonHeader, IonToolbar, IonTitle, IonButtons, IonBackButton, IonContent, RequestStatusComponent],
  template: `
    <ion-header class="ion-no-border">
      <ion-toolbar color="light">
        <ion-buttons slot="start"><ion-back-button defaultHref="/tabs/plus" text="" /></ion-buttons>
        <ion-title>Équipes</ion-title>
      </ion-toolbar>
    </ion-header>
    <ion-content>
      <div class="flex flex-col gap-3 px-4 py-4">
        <sfa-request-status [loading]="teams.loading()" [error]="teams.error()" (retry)="ionViewWillEnter()" />
        @if (teams.value(); as items) {
          @for (team of items; track team.id) {
            <div class="card">
              <h2 class="font-semibold">{{ team.name }}</h2>
              <p class="text-sm text-night-900/65">{{ team.category }} · Saison {{ team.season }}</p>
              @if (auth.hasRole('coach') && auth.currentUser()?.teamIds?.includes(team.id)) {
                <p class="mt-2 text-sm font-medium text-pitch">Votre équipe</p>
              }
            </div>
          } @empty {
            <p class="py-3 text-sm text-night-900/65">Aucune équipe disponible.</p>
          }
        }
      </div>
    </ion-content>
  `,
})
export class TeamsPage {
  private readonly service = inject(TeamService);
  readonly auth = inject(AuthService);
  readonly teams = new RequestState<Team[]>();

  ionViewWillEnter(): void {
    this.teams.load(this.service.list());
  }
}
