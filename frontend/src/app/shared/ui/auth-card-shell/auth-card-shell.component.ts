import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthBrandComponent } from '../auth-brand/auth-brand.component';
import { IconComponent } from '../icon/icon.component';

@Component({
  selector: 'sfa-auth-card-shell',
  standalone: true,
  imports: [RouterLink, AuthBrandComponent, IconComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="relative flex min-h-screen flex-col items-center justify-center overflow-hidden bg-night-900 px-6 py-16">
      <ng-content select="[decoration]"></ng-content>

      <div class="relative z-10 mb-10">
        <sfa-auth-brand [size]="38" [light]="true" [compact]="true" />
      </div>

      <div class="relative z-10 w-full max-w-md rounded-2xl bg-white p-8 shadow-2xl">
        <ng-content></ng-content>
      </div>

      @if (showBack()) {
        <a routerLink="/connexion" [queryParams]="{ returnUrl: returnUrl() }" class="relative z-10 mt-8 flex items-center gap-2 text-sm text-white/70 hover:text-white">
          <sfa-icon name="chevron-left" [size]="16" />
          Retour à la connexion
        </a>
      }
    </div>
  `,
})
export class AuthCardShellComponent {
  readonly showBack = input(true);
  readonly returnUrl = input<string | null>(null);
}
