import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { FEATURE_ROLES } from '../../../core/app-access';
import { UserRole } from '../../../core/models/user.model';
import { AuthService } from '../../../core/services/auth.service';
import { IconComponent } from '../../ui/icon/icon.component';
import { LogoComponent } from '../../ui/logo/logo.component';

interface NavItem {
  label: string;
  icon: string;
  path: string;
  roles?: UserRole[];
}

const NAV_ITEMS: NavItem[] = [
  { label: 'Tableau de bord', icon: 'grid', path: '/tableau-de-bord' },
  { label: 'Joueurs', icon: 'users', path: '/joueurs', roles: FEATURE_ROLES.players },
  { label: 'Équipes', icon: 'shield', path: '/equipes' },
  { label: 'Entraînements', icon: 'calendar', path: '/entrainements' },
  { label: 'Matchs', icon: 'target', path: '/matchs' },
  { label: 'Paiements', icon: 'credit-card', path: '/paiements', roles: FEATURE_ROLES.payments },
  { label: 'Communication', icon: 'message-square', path: '/communication' },
  { label: 'Analyse vidéo', icon: 'video', path: '/analyse-video', roles: FEATURE_ROLES.video },
  { label: 'Suivi médical', icon: 'shield-check', path: '/suivi-medical', roles: FEATURE_ROLES.medical },
  { label: 'Invitations', icon: 'mail', path: '/invitations', roles: FEATURE_ROLES.invitations },
  { label: 'Paramètres', icon: 'sun', path: '/parametres' },
];

@Component({
  selector: 'sfa-sidebar',
  standalone: true,
  imports: [RouterLink, RouterLinkActive, IconComponent, LogoComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <aside class="flex h-full flex-col bg-night-900 px-4 py-3 text-white lg:w-64 lg:overflow-y-auto lg:px-5 lg:py-6">
      <div class="flex items-center justify-between gap-2 lg:mb-8">
        <a routerLink="/tableau-de-bord" class="flex items-center gap-3">
          <sfa-logo [size]="40" />
          <span class="font-display leading-none">
            <span class="block text-lg font-bold tracking-wide text-white">SMART FOOTBALL</span>
            <span class="block text-xs font-semibold tracking-[0.2em] text-amber-600">ACADEMY</span>
          </span>
        </a>

        <button type="button" aria-label="Se déconnecter" (click)="logout()"
          class="rounded-md p-2 text-white/80 hover:bg-white/10 lg:hidden">
          <sfa-icon name="log-out" [size]="19" />
        </button>
      </div>
      <nav aria-label="Navigation principale" class="mt-3 flex gap-1 overflow-x-auto lg:mt-0 lg:flex-1 lg:flex-col lg:overflow-visible">
          @for (item of navItems(); track item.path) {
            <a
              [routerLink]="item.path"
              routerLinkActive="bg-pitch text-white"
              ariaCurrentWhenActive="page"
              class="flex shrink-0 items-center gap-2 whitespace-nowrap rounded-md px-3 py-2 text-sm font-medium text-white/80 hover:bg-white/10 hover:text-white"
            >
              <sfa-icon [name]="item.icon" [size]="19" />
              <span class="flex-1">{{ item.label }}</span>
            </a>
          }
      </nav>

      <button
        type="button"
        (click)="logout()"
        class="mt-4 hidden items-center gap-3 rounded-md px-3 py-2 text-left text-sm font-medium text-white/80 hover:bg-white/10 lg:flex"
      >
        <sfa-icon name="log-out" [size]="19" />
        Se déconnecter
      </button>
      @if (logoutError()) {
        <p class="mt-2 text-sm text-white" role="alert">Impossible de terminer la déconnexion.</p>
      }
    </aside>
  `,
})
export class SidebarComponent {
  private readonly auth = inject(AuthService);
  readonly navItems = computed(() => NAV_ITEMS.filter((item) => !item.roles || this.auth.hasAnyRole(...item.roles)));
  readonly logoutError = signal(false);

  logout(): void {
    void this.auth.logout().catch(() => this.logoutError.set(true));
  }
}
