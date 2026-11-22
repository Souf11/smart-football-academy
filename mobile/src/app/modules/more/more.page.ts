import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { IonContent, IonHeader, IonIcon, IonTitle, IonToolbar } from '@ionic/angular/standalone';
import { AuthService } from '../../core/services/auth.service';
import { AvatarComponent } from '../../shared/ui/avatar/avatar.component';

interface MenuEntry {
  label: string;
  description: string;
  icon: string;
  path: string;
}

const ENTRIES: MenuEntry[] = [
  { label: 'Équipes', description: 'Effectifs et catégories U9 à U19', icon: 'shield-outline', path: '/equipes' },
  { label: 'Paiements', description: 'Cotisations, reçus et relances', icon: 'card-outline', path: '/paiements' },
  { label: 'Communication', description: 'Annonces et messagerie', icon: 'chatbubbles-outline', path: '/communication' },
  { label: 'Analyse vidéo IA', description: 'Statistiques et cartes de chaleur', icon: 'videocam-outline', path: '/analyse-video' },
  { label: 'Paramètres', description: 'Compte, sécurité, académie', icon: 'settings-outline', path: '/parametres' },
];

@Component({
  selector: 'sfa-more',
  standalone: true,
  imports: [CommonModule, RouterLink, IonHeader, IonToolbar, IonTitle, IonContent, IonIcon, AvatarComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ion-header class="ion-no-border">
      <ion-toolbar color="light">
        <ion-title class="font-display text-xl font-bold uppercase">Plus</ion-title>
      </ion-toolbar>
    </ion-header>

    <ion-content [fullscreen]="true">
      <div class="px-4 py-4">
        <div class="card mb-4 flex items-center gap-3">
          <sfa-avatar [initials]="initials()" [size]="44" />
          <div>
            <p class="font-semibold text-night-900">{{ fullName() }}</p>
            <p class="text-sm capitalize text-night-900/50">{{ roleLabel() }}</p>
          </div>
        </div>

        <div class="card divide-y divide-night-900/6 p-0">
          @for (entry of entries(); track entry.path) {
            <a [routerLink]="entry.path" class="flex items-center gap-3 px-4 py-3.5 first:rounded-t-2xl last:rounded-b-2xl active:bg-mist">
              <div class="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-pitch-50 text-pitch">
                <ion-icon [name]="entry.icon" class="text-lg" />
              </div>
              <div class="min-w-0 flex-1">
                <p class="font-semibold text-night-900">{{ entry.label }}</p>
                <p class="truncate text-sm text-night-900/50">{{ entry.description }}</p>
              </div>
              <ion-icon name="chevron-forward-outline" class="shrink-0 text-night-900/30" />
            </a>
          }
        </div>

        <button type="button" (click)="logout()" class="btn-secondary mt-4 w-full">
          <ion-icon name="log-out-outline" class="text-base" />
          Se déconnecter
        </button>
      </div>
    </ion-content>
  `,
})
export class MorePage {
  private readonly auth = inject(AuthService);

  readonly entries = computed(() => ENTRIES.filter((entry) => {
    if (entry.path === '/paiements') return this.auth.hasRole('admin', 'parent', 'player');
    if (entry.path === '/analyse-video') return this.auth.hasRole('admin', 'technical_director', 'coach', 'medical', 'analyst', 'parent', 'player');
    return true;
  }));

  readonly fullName = computed(() => {
    const user = this.auth.currentUser();
    return user ? `${user.firstName} ${user.lastName}` : '';
  });
  readonly initials = computed(() => {
    const user = this.auth.currentUser();
    return user ? `${user.firstName.charAt(0)}${user.lastName.charAt(0)}`.toUpperCase() : '';
  });
  readonly roleLabel = computed(() => {
    const role = this.auth.currentUser()?.role;
    const labels = {
      super_admin: 'Super administrateur', admin: 'Administrateur', technical_director: 'Direction technique',
      coach: 'Coach', medical: 'Personnel médical', analyst: 'Analyste', parent: 'Parent', player: 'Joueur', scout: 'Recruteur',
    };
    return role ? labels[role] : '';
  });

  logout(): void {
    void this.auth.logout();
  }
}
