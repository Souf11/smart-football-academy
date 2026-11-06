import { ChangeDetectionStrategy, Component } from '@angular/core';
import { IonIcon, IonLabel, IonRouterOutlet, IonTabBar, IonTabButton, IonTabs } from '@ionic/angular/standalone';

@Component({
  selector: 'sfa-tabs',
  standalone: true,
  imports: [IonTabs, IonTabBar, IonTabButton, IonIcon, IonLabel, IonRouterOutlet],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ion-tabs>
      <ion-router-outlet></ion-router-outlet>
      <ion-tab-bar slot="bottom">
        <ion-tab-button tab="accueil" href="/tabs/accueil">
          <ion-icon name="home-outline" />
          <ion-label>Accueil</ion-label>
        </ion-tab-button>
        <ion-tab-button tab="joueurs" href="/tabs/joueurs">
          <ion-icon name="people-outline" />
          <ion-label>Joueurs</ion-label>
        </ion-tab-button>
        <ion-tab-button tab="entrainements" href="/tabs/entrainements">
          <ion-icon name="calendar-outline" />
          <ion-label>Séances</ion-label>
        </ion-tab-button>
        <ion-tab-button tab="matchs" href="/tabs/matchs">
          <ion-icon name="football-outline" />
          <ion-label>Matchs</ion-label>
        </ion-tab-button>
        <ion-tab-button tab="plus" href="/tabs/plus">
          <ion-icon name="menu-outline" />
          <ion-label>Plus</ion-label>
        </ion-tab-button>
      </ion-tab-bar>
    </ion-tabs>
  `,
})
export class TabsPage {}
