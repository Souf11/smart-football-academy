import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { Router, RouterLink, RouterLinkActive } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { IconComponent } from '../../ui/icon/icon.component';
import { LogoComponent } from '../../ui/logo/logo.component';

interface NavItem {
  label: string;
  icon: string;
  path: string;
  badge?: string;
}

const NAV_ITEMS: NavItem[] = [
  { label: 'Tableau de bord', icon: 'grid', path: '/tableau-de-bord' },
  { label: 'Joueurs', icon: 'users', path: '/joueurs' },
  { label: 'Équipes', icon: 'shield', path: '/equipes' },
  { label: 'Entraînements', icon: 'calendar', path: '/entrainements' },
  { label: 'Matchs', icon: 'target', path: '/matchs' },
  { label: 'Paiements', icon: 'credit-card', path: '/paiements' },
  { label: 'Communication', icon: 'message-square', path: '/communication' },
  { label: 'Analyse vidéo', icon: 'video', path: '/analyse-video', badge: 'IA' },
  { label: 'Paramètres', icon: 'sun', path: '/parametres' },
];

@Component({
  selector: 'sfa-sidebar',
  standalone: true,
  imports: [RouterLink, RouterLinkActive, IconComponent, LogoComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <aside class="flex h-full w-72 shrink-0 flex-col justify-between bg-night-900 px-5 py-6 text-white">
      <div>
        <a routerLink="/tableau-de-bord" class="mb-8 flex items-center gap-3 px-1">
          <sfa-logo [size]="40" />
          <span class="font-display leading-none">
            <span class="block text-lg font-bold tracking-wide text-white">SMART FOOTBALL</span>
            <span class="block text-xs font-semibold tracking-[0.2em] text-amber-600">ACADEMY</span>
          </span>
        </a>

        <nav class="flex flex-col gap-1">
          @for (item of navItems; track item.path) {
            <a
              [routerLink]="item.path"
              routerLinkActive="bg-pitch text-white"
              class="flex items-center gap-3 rounded-xl px-3 py-2.5 text-[15px] font-medium text-white/80 transition hover:bg-white/5 hover:text-white"
            >
              <sfa-icon [name]="item.icon" [size]="19" />
              <span class="flex-1">{{ item.label }}</span>
              @if (item.badge) {
                <span class="rounded-md bg-amber-600 px-1.5 py-0.5 text-[10px] font-bold text-night-900">{{
                  item.badge
                }}</span>
              }
            </a>
          }
        </nav>
      </div>

      <button
        type="button"
        (click)="logout()"
        class="flex items-center gap-3 rounded-xl px-3 py-2.5 text-left text-[15px] font-medium text-white/70 transition hover:bg-white/5 hover:text-white"
      >
        <sfa-icon name="log-out" [size]="19" />
        Se déconnecter
      </button>
    </aside>
  `,
})
export class SidebarComponent {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  readonly navItems = NAV_ITEMS;

  logout(): void {
    this.auth.logout();
    this.router.navigate(['/connexion']);
  }
}
