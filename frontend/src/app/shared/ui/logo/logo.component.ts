import { ChangeDetectionStrategy, Component, Input } from '@angular/core';

@Component({
  selector: 'sfa-logo',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <svg [attr.width]="size" [attr.height]="size" viewBox="0 0 64 64" fill="none">
      <path d="M32 4 L58 14 V30 C58 46 47 56 32 60 C17 56 6 46 6 30 V14 Z" fill="#0F2A1A" />
      <path d="M32 8 L54 17 V30 C54 44 44.5 53 32 56.5 C19.5 53 10 44 10 30 V17 Z" fill="#0B7A3B" />
      <path
        d="M32 11 L51 19 V30 C51 42.5 42.5 50.5 32 53.5 C21.5 50.5 13 42.5 13 30 V19 Z"
        fill="none"
        stroke="#F59E0B"
        stroke-width="2"
      />
      <circle cx="32" cy="27" r="9" fill="#fff" stroke="#0F2A1A" stroke-width="2" />
      <path d="M32 23.7 35.14 25.98 33.94 29.67 30.06 29.67 28.86 25.98Z" fill="#0F2A1A" />
      <path
        d="M32 19.2V23.7M39.42 24.59 35.14 25.98M36.58 33.31 33.94 29.67M27.42 33.31 30.06 29.67M24.58 24.59 28.86 25.98"
        stroke="#0F2A1A"
        stroke-width="1.3"
        stroke-linecap="round"
      />
      <circle cx="26" cy="38" r="2.4" fill="#F59E0B" />
      <circle cx="22" cy="43.5" r="2" fill="#F59E0B" />
      <circle cx="19" cy="48.5" r="1.6" fill="#F59E0B" />
    </svg>
  `,
})
export class LogoComponent {
  @Input() size = 40;
}
