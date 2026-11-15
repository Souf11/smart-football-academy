import { ChangeDetectionStrategy, Component, Input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { LogoComponent } from '../logo/logo.component';

@Component({
  selector: 'sfa-auth-brand',
  standalone: true,
  imports: [RouterLink, LogoComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <a routerLink="/connexion" class="flex items-center gap-3">
      <sfa-logo [size]="size" />
      <span class="font-display leading-none" [class.text-white]="light">
        <span class="block font-bold tracking-wide" [class]="compact ? 'text-base' : 'text-lg'">SMART FOOTBALL</span>
        <span class="block font-semibold tracking-[0.2em] text-amber-600" [class]="compact ? 'text-[10px]' : 'text-xs'">ACADEMY</span>
      </span>
    </a>
  `,
})
export class AuthBrandComponent {
  @Input() size = 40;
  @Input() light = false;
  @Input() compact = false;
}
