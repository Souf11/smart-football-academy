import { ChangeDetectionStrategy, Component, Input } from '@angular/core';

@Component({
  selector: 'sfa-icon',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <svg
      class="block shrink-0"
      aria-hidden="true"
      [attr.width]="size"
      [attr.height]="size"
      viewBox="0 0 24 24"
      fill="none"
      [attr.stroke]="color || 'currentColor'"
      [attr.stroke-width]="strokeWidth"
      stroke-linecap="round"
      stroke-linejoin="round"
    >
      @switch (name) {
        @case ('grid') {
          <rect x="3" y="3" width="7" height="7" rx="1.5"/>
          <rect x="14" y="3" width="7" height="7" rx="1.5"/>
          <rect x="3" y="14" width="7" height="7" rx="1.5"/>
          <rect x="14" y="14" width="7" height="7" rx="1.5"/>
        }
        @case ('users') {
          <circle cx="9" cy="8" r="3.2"/>
          <path d="M2.8 20c0-3.4 2.8-6.1 6.2-6.1s6.2 2.7 6.2 6.1"/>
          <circle cx="17.3" cy="8.8" r="2.4"/>
          <path d="M15.2 20c.2-2.7 2.1-4.8 4.6-5.3"/>
        }
        @case ('user') {
          <circle cx="12" cy="8" r="3.6"/>
          <path d="M4.5 20.2c0-4.1 3.4-7.4 7.5-7.4s7.5 3.3 7.5 7.4"/>
        }
        @case ('shield') {
          <path d="M12 3.2 19 6v5.3c0 5.2-3.6 8.9-7 10.2-3.4-1.3-7-5-7-10.2V6l7-2.8Z"/>
        }
        @case ('calendar') {
          <rect x="3" y="5" width="18" height="16" rx="2.2"/>
          <line x1="8" y1="3" x2="8" y2="7.5"/>
          <line x1="16" y1="3" x2="16" y2="7.5"/>
          <line x1="3" y1="10" x2="21" y2="10"/>
        }
        @case ('target') {
          <circle cx="12" cy="12" r="8.2"/>
          <circle cx="12" cy="12" r="4.4"/>
          <circle cx="12" cy="12" r="1.1" fill="currentColor" stroke="none"/>
        }
        @case ('credit-card') {
          <rect x="2.3" y="5.3" width="19.4" height="13.4" rx="2.2"/>
          <line x1="2.3" y1="10" x2="21.7" y2="10"/>
          <line x1="5.5" y1="14.6" x2="9.5" y2="14.6"/>
        }
        @case ('message-square') {
          <path d="M4 5h16a1 1 0 0 1 1 1v10.2a1 1 0 0 1-1 1H9.3L5 21v-3.8H4a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1Z"/>
        }
        @case ('video') {
          <rect x="2.5" y="6.3" width="13" height="11.4" rx="2"/>
          <path d="M15.5 10.2 21.5 6.6v10.8l-6-3.6Z"/>
        }
        @case ('sun') {
          <circle cx="12" cy="12" r="4.1"/>
          <line x1="12" y1="2.2" x2="12" y2="5.2"/>
          <line x1="12" y1="18.8" x2="12" y2="21.8"/>
          <line x1="2.2" y1="12" x2="5.2" y2="12"/>
          <line x1="18.8" y1="12" x2="21.8" y2="12"/>
          <line x1="4.9" y1="4.9" x2="7" y2="7"/>
          <line x1="17" y1="17" x2="19.1" y2="19.1"/>
          <line x1="4.9" y1="19.1" x2="7" y2="17"/>
          <line x1="17" y1="7" x2="19.1" y2="4.9"/>
        }
        @case ('log-out') {
          <path d="M9 21H5.2a2.2 2.2 0 0 1-2.2-2.2V5.2A2.2 2.2 0 0 1 5.2 3H9"/>
          <polyline points="16 17 21 12 16 7"/>
          <line x1="21" y1="12" x2="9" y2="12"/>
        }
        @case ('search') {
          <circle cx="11" cy="11" r="7"/>
          <line x1="21" y1="21" x2="16.6" y2="16.6"/>
        }
        @case ('bell') {
          <path d="M18 8.2a6 6 0 1 0-12 0c0 6.8-3 8.8-3 8.8h18s-3-2-3-8.8Z"/>
          <path d="M13.7 21a2 2 0 0 1-3.4 0"/>
        }
        @case ('mail') {
          <rect x="2.3" y="5" width="19.4" height="14" rx="2.2"/>
          <polyline points="3 6.2 12 13 21 6.2"/>
        }
        @case ('lock') {
          <rect x="4.5" y="10.5" width="15" height="10.2" rx="2.2"/>
          <path d="M8 10.5V7.3a4 4 0 0 1 8 0v3.2"/>
        }
        @case ('eye') {
          <path d="M1.3 12S5 5.2 12 5.2 22.7 12 22.7 12 19 18.8 12 18.8 1.3 12 1.3 12Z"/>
          <circle cx="12" cy="12" r="3"/>
        }
        @case ('eye-off') {
          <path d="M3.5 3.5l17 17"/>
          <path d="M10.6 5.4C11 5.3 11.5 5.2 12 5.2c7 0 10.7 6.8 10.7 6.8a19 19 0 0 1-3.2 4.2M7 6.9A18.9 18.9 0 0 0 1.3 12S5 18.8 12 18.8c1.3 0 2.5-.2 3.6-.6"/>
          <path d="M9.5 10.5a3 3 0 0 0 4.1 4.1"/>
        }
        @case ('key') {
          <circle cx="7.6" cy="15.6" r="4.4"/>
          <path d="M10.7 12.5 19.8 3.4M15.6 7l2.6 2.6M12.6 10 15 12.4"/>
        }
        @case ('shield-check') {
          <path d="M12 3.2 19 6v5.3c0 5.2-3.6 8.9-7 10.2-3.4-1.3-7-5-7-10.2V6l7-2.8Z"/>
          <polyline points="9 12 11.3 14.3 15.3 9.6"/>
        }
        @case ('chevron-left') {
          <polyline points="15 18 9 12 15 6"/>
        }
        @case ('chevron-right') {
          <polyline points="9 18 15 12 9 6"/>
        }
        @case ('chevron-down') {
          <polyline points="6 9 12 15 18 9"/>
        }
        @case ('check') {
          <polyline points="20 6 9 17 4 12"/>
        }
        @case ('check-circle') {
          <circle cx="12" cy="12" r="9"/>
          <polyline points="8 12.3 10.8 15.2 16 9.3"/>
        }
        @case ('x') {
          <line x1="18" y1="6" x2="6" y2="18"/>
          <line x1="6" y1="6" x2="18" y2="18"/>
        }
        @case ('alert-circle') {
          <circle cx="12" cy="12" r="9"/>
          <line x1="12" y1="7.5" x2="12" y2="13"/>
          <circle cx="12" cy="16.4" r="0.9" fill="currentColor" stroke="none"/>
        }
        @case ('clock') {
          <circle cx="12" cy="12" r="9"/>
          <polyline points="12 7.2 12 12 15.8 14.2"/>
        }
        @case ('plus') {
          <line x1="12" y1="5" x2="12" y2="19"/>
          <line x1="5" y1="12" x2="19" y2="12"/>
        }
        @case ('download') {
          <path d="M12 3v12"/>
          <polyline points="7 11 12 16 17 11"/>
          <path d="M4.5 19h15"/>
        }
        @case ('upload-cloud') {
          <path d="M7.2 18h9.8a4 4 0 0 0 .5-7.97A5.5 5.5 0 0 0 7.3 9.2 4 4 0 0 0 7.2 18Z"/>
          <polyline points="9.3 13.6 12 11 14.7 13.6"/>
          <line x1="12" y1="11" x2="12" y2="17.3"/>
        }
        @case ('send') {
          <line x1="21" y1="3" x2="10" y2="14"/>
          <polygon points="21 3 14 21 10 14 3 10 21 3"/>
        }
        @case ('file-text') {
          <path d="M6.5 3h7l5 5v13h-12Z"/>
          <polyline points="13.5 3 13.5 8 18.5 8"/>
          <line x1="9" y1="13" x2="15" y2="13"/>
          <line x1="9" y1="16.5" x2="15" y2="16.5"/>
        }
        @case ('trending-up') {
          <polyline points="3 17 9.5 10.5 13.5 14.5 21 6.5"/>
          <polyline points="15 6.5 21 6.5 21 12.5"/>
        }
        @case ('arrow-right') {
          <line x1="4" y1="12" x2="20" y2="12"/>
          <polyline points="13 5 20 12 13 19"/>
        }
        @case ('laptop') {
          <rect x="3.5" y="4.5" width="17" height="11.5" rx="1.6"/>
          <line x1="2" y1="19.5" x2="22" y2="19.5"/>
        }
        @case ('smartphone') {
          <rect x="7.5" y="2.5" width="9" height="19" rx="1.8"/>
          <line x1="10.6" y1="18" x2="13.4" y2="18"/>
        }
        @case ('phone') {
          <path d="M6.2 3.8 9.6 7.2a1.4 1.4 0 0 1-.1 2L8 10.7a13.8 13.8 0 0 0 5.3 5.3l1.5-1.5a1.4 1.4 0 0 1 2-.1l3.4 3.4a1.4 1.4 0 0 1 0 2l-1.2 1.2c-.8.8-2 1.1-3 .7a19.6 19.6 0 0 1-11.6-11.6c-.4-1 -.1-2.2.7-3L4.2 5.8a1.4 1.4 0 0 1 2-2Z"/>
        }
        @case ('filter') {
          <polygon points="4 4 20 4 14 12.5 14 19 10 21 10 12.5 4 4"/>
        }
        @case ('menu') {
          <path d="M4 6.5h16M4 12h16M4 17.5h16"/>
        }
        @case ('settings') {
          <circle cx="12" cy="12" r="3"/>
          <path d="M12.2 2h-.4a2 2 0 0 0-2 2v.2a2 2 0 0 1-1 1.7l-.4.3a2 2 0 0 1-2 0l-.2-.1a2 2 0 0 0-2.7.7l-.2.4a2 2 0 0 0 .7 2.7l.2.1a2 2 0 0 1 1 1.7v.6a2 2 0 0 1-1 1.7l-.2.1a2 2 0 0 0-.7 2.7l.2.4a2 2 0 0 0 2.7.7l.2-.1a2 2 0 0 1 2 0l.4.3a2 2 0 0 1 1 1.7v.2a2 2 0 0 0 2 2h.4a2 2 0 0 0 2-2v-.2a2 2 0 0 1 1-1.7l.4-.3a2 2 0 0 1 2 0l.2.1a2 2 0 0 0 2.7-.7l.2-.4a2 2 0 0 0-.7-2.7l-.2-.1a2 2 0 0 1-1-1.7v-.6a2 2 0 0 1 1-1.7l.2-.1a2 2 0 0 0 .7-2.7l-.2-.4a2 2 0 0 0-2.7-.7l-.2.1a2 2 0 0 1-2 0l-.4-.3a2 2 0 0 1-1-1.7V4a2 2 0 0 0-2-2Z"/>
        }
        @case ('activity') {
          <path d="M3 12h4l3-8 4 16 3-8h4"/>
        }
        @case ('refresh') {
          <path d="M20 11a8 8 0 0 0-14.3-4L4 9M4 4v5h5M4 13a8 8 0 0 0 14.3 4l1.7-2M20 20v-5h-5"/>
        }
        @default {
          <circle cx="12" cy="12" r="9"/>
        }
      }
    </svg>
  `,
})
export class IconComponent {
  @Input() name = 'circle';
  @Input() size = 20;
  @Input() strokeWidth = 1.8;
  @Input() color?: string;
}
