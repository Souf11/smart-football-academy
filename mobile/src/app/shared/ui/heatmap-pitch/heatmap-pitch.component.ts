import { ChangeDetectionStrategy, Component, Input } from '@angular/core';
import { HeatZone } from '../../../core/models/video-analysis.model';

@Component({
  selector: 'sfa-heatmap-pitch',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="relative overflow-hidden rounded-xl bg-gradient-to-br from-night-900 to-pitch-700" style="aspect-ratio: 16 / 10">
      <svg class="absolute inset-0 h-full w-full" viewBox="0 0 100 62.5" preserveAspectRatio="none">
        <rect x="1.5" y="1.5" width="97" height="59.5" fill="none" stroke="white" stroke-opacity="0.22" stroke-width="0.5" rx="2" />
        <line x1="50" y1="1.5" x2="50" y2="61" stroke="white" stroke-opacity="0.22" stroke-width="0.5" />
        <circle cx="50" cy="31.25" r="9" fill="none" stroke="white" stroke-opacity="0.22" stroke-width="0.5" />
        <rect x="1.5" y="16" width="14" height="29.5" fill="none" stroke="white" stroke-opacity="0.22" stroke-width="0.5" />
        <rect x="84.5" y="16" width="14" height="29.5" fill="none" stroke="white" stroke-opacity="0.22" stroke-width="0.5" />
      </svg>

      @for (zone of zones; track $index) {
        <div
          class="absolute -translate-x-1/2 -translate-y-1/2 rounded-full blur-xl"
          [style.left.%]="zone.x"
          [style.top.%]="zone.y"
          [style.width.px]="70 + zone.intensity * 110"
          [style.height.px]="70 + zone.intensity * 110"
          [style.background]="'radial-gradient(circle, rgba(245,158,11,' + zone.intensity + ') 0%, rgba(245,158,11,0) 70%)'"
        ></div>
      }
    </div>
  `,
})
export class HeatmapPitchComponent {
  @Input() zones: HeatZone[] = [];
}
