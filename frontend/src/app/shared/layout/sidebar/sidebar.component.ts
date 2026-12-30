import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { FEATURE_ROLES } from '../../../core/app-access';
import { USER_ROLE_LABELS, UserRole } from '../../../core/models/user.model';
import { AuthService } from '../../../core/services/auth.service';
import { AvatarComponent } from '../../ui/avatar/avatar.component';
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
  { label: 'Suivi médical', icon: 'activity', path: '/suivi-medical', roles: FEATURE_ROLES.medical },
  { label: 'Invitations', icon: 'mail', path: '/invitations', roles: FEATURE_ROLES.invitations },
  { label: 'Paramètres', icon: 'settings', path: '/parametres' },
];

@Component({
  selector: 'sfa-sidebar',
  standalone: true,
  imports: [RouterLink, RouterLinkActive, AvatarComponent, IconComponent, LogoComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '(document:keydown.escape)': 'menuOpen.set(false)', '(window:resize)': 'closeOnDesktop()' },
  template: `
    <aside class="flex h-full flex-col bg-night-900 text-white lg:w-60">
      <div class="flex h-14 shrink-0 items-center justify-between gap-2 px-4 lg:h-20 lg:px-5">
        <a routerLink="/tableau-de-bord" class="flex items-center gap-3 focus-visible:outline-amber" (click)="menuOpen.set(false)">
          <sfa-logo [size]="34" />
          <span class="font-display leading-none">
            <span class="block text-lg font-bold tracking-wide text-white">SMART FOOTBALL</span>
            <span class="block text-xs font-semibold tracking-[0.2em] text-amber-600">ACADEMY</span>
          </span>
        </a>
        <button type="button" class="-mr-2 flex h-10 w-10 items-center justify-center rounded-lg text-white hover:bg-white/10 focus-visible:outline-amber lg:hidden"
          [attr.aria-label]="menuOpen() ? 'Fermer le menu' : 'Ouvrir le menu'" [attr.aria-expanded]="menuOpen()" aria-controls="navigation" (click)="menuOpen.set(!menuOpen())">
          <sfa-icon [name]="menuOpen() ? 'x' : 'menu'" [size]="22" />
        </button>
      </div>

      <div id="navigation" class="inset-x-0 bottom-0 top-14 z-40 flex-col bg-night-900 lg:static lg:flex lg:min-h-0 lg:flex-1"
        [class]="menuOpen() ? 'fixed flex' : 'hidden'">
        <nav aria-label="Navigation principale" class="flex min-h-0 flex-1 flex-col gap-0.5 overflow-y-auto px-3 py-2">
          @for (item of navItems(); track item.path) {
            <a [routerLink]="item.path" routerLinkActive="!bg-pitch !text-white" ariaCurrentWhenActive="page" (click)="menuOpen.set(false)"
              class="flex h-11 shrink-0 items-center gap-3 rounded-lg px-3 text-sm font-medium text-white/80 transition-colors duration-150 hover:bg-white/10 hover:text-white focus-visible:outline-offset-[-2px] focus-visible:outline-amber lg:h-10">
              <sfa-icon [name]="item.icon" [size]="18" />
              {{ item.label }}
            </a>
          }
        </nav>

        <div class="shrink-0 border-t border-white/15 p-3">
          @if (logoutError()) {
            <p class="mb-2 px-2 text-sm text-white" role="alert">Impossible de terminer la déconnexion.</p>
          }
          <div class="flex items-center gap-3 pl-2">
            @if (user(); as account) {
              <sfa-avatar [initials]="account.initials" [size]="34" />
              <div class="min-w-0 flex-1">
                <p class="truncate text-sm font-semibold">{{ account.name }}</p>
                <p class="truncate text-xs text-white/75">{{ account.role }}</p>
              </div>
            }
            <button type="button" aria-label="Se déconnecter" title="Se déconnecter" (click)="logout()"
              class="ml-auto flex h-10 w-10 shrink-0 items-center justify-center rounded-lg text-white/80 transition-colors hover:bg-white/10 hover:text-white focus-visible:outline-amber">
              <sfa-icon name="log-out" [size]="18" />
            </button>
          </div>
        </div>
      </div>
    </aside>
  `,
})
export class SidebarComponent {
  private readonly auth = inject(AuthService);
  readonly navItems = computed(() => NAV_ITEMS.filter((item) => !item.roles || this.auth.hasAnyRole(...item.roles)));
  readonly logoutError = signal(false);
  readonly menuOpen = signal(false);
  readonly user = computed(() => {
    const user = this.auth.currentUser();
    if (!user) return null;
    const names = [user.firstName, user.lastName].filter(Boolean);
    const role = user.role ? USER_ROLE_LABELS[user.role] : '';
    return { name: names.join(' ') || user.email || 'Mon compte', role, initials: names.map((name) => name[0]).join('').toUpperCase() || '?' };
  });

  closeOnDesktop(): void {
    if (window.innerWidth >= 1024) this.menuOpen.set(false);
  }

  logout(): void {
    void this.auth.logout().catch(() => this.logoutError.set(true));
  }
}
