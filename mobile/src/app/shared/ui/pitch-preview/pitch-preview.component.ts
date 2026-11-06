import { ChangeDetectionStrategy, Component, Input } from '@angular/core';

@Component({
  selector: 'sfa-pitch-preview',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <svg viewBox="0 0 400 300" class="w-full" [class.max-w-md]="compact">
      <defs>
        <radialGradient id="glow" cx="50%" cy="50%" r="50%">
          <stop offset="0%" stop-color="#F59E0B" stop-opacity="0.55" />
          <stop offset="100%" stop-color="#F59E0B" stop-opacity="0" />
        </radialGradient>
      </defs>

      <rect x="10" y="10" width="380" height="280" rx="18" fill="none" stroke="white" stroke-opacity="0.2" stroke-width="2" />
      <line x1="200" y1="10" x2="200" y2="290" stroke="white" stroke-opacity="0.18" stroke-width="2" />
      <circle cx="200" cy="150" r="46" fill="none" stroke="white" stroke-opacity="0.18" stroke-width="2" />
      <rect x="10" y="88" width="68" height="124" fill="none" stroke="white" stroke-opacity="0.18" stroke-width="2" />
      <rect x="322" y="88" width="68" height="124" fill="none" stroke="white" stroke-opacity="0.18" stroke-width="2" />

      <circle cx="285" cy="112" r="55" fill="url(#glow)" />

      <circle cx="128" cy="86" r="6" fill="white" />
      <circle cx="172" cy="214" r="6" fill="white" />
      <circle cx="252" cy="224" r="6" fill="white" />
      <circle cx="96" cy="188" r="6" fill="white" fill-opacity="0.9" />
      <circle cx="238" cy="168" r="6" fill="none" stroke="white" stroke-width="2" />
      <circle cx="312" cy="196" r="6" fill="none" stroke="white" stroke-width="2" />
      <circle cx="162" cy="60" r="6" fill="none" stroke="white" stroke-width="2" />

      <polyline
        points="98,222 150,194 200,166 248,134"
        fill="none"
        stroke="#F59E0B"
        stroke-width="3"
        stroke-linecap="round"
        stroke-dasharray="1 10"
      />

      <rect x="262" y="94" width="40" height="22" rx="5" fill="#F59E0B" />
      <text x="282" y="109" text-anchor="middle" font-size="13" font-weight="700" fill="#0F2A1A" font-family="'Barlow Condensed', sans-serif">
        #10
      </text>
      <circle cx="284" cy="128" r="7" fill="white" stroke="#F59E0B" stroke-width="2" />
    </svg>
  `,
})
export class PitchPreviewComponent {
  @Input() compact = false;
}
