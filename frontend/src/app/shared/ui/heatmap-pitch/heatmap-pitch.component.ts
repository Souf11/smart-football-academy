import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { HeatZone } from '../../../core/models/video-analysis.model';

@Component({
  selector: 'sfa-heatmap-pitch',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <svg class="block w-full rounded-xl" viewBox="-3 -3 111 74" role="img" [attr.aria-label]="label()">
      <defs><filter [attr.id]="blurId" x="-20%" y="-20%" width="140%" height="140%"><feGaussianBlur stdDeviation="2.6" /></filter></defs>
      <rect x="-3" y="-3" width="111" height="74" fill="#0b6a34" />
      <g [attr.filter]="'url(#' + blurId + ')'">
        @for (cell of cells(); track $index) {
          <circle [attr.cx]="cell.x" [attr.cy]="cell.y" [attr.r]="4.2" [attr.fill]="cell.colour" [attr.fill-opacity]="cell.opacity" />
        }
      </g>
      <g fill="none" stroke="#fff" stroke-opacity="0.75" stroke-width="0.35">
        <rect width="105" height="68" /><path d="M52.5 0V68" /><circle cx="52.5" cy="34" r="9.15" />
        <path d="M0 13.84H16.5V54.16H0M105 13.84H88.5V54.16H105M0 24.84H5.5V43.16H0M105 24.84H99.5V43.16H105" />
        <path d="M16.5 26.7A9.15 9.15 0 0 1 16.5 41.3M88.5 26.7A9.15 9.15 0 0 0 88.5 41.3" />
      </g>
    </svg>
  `,
})
export class HeatmapPitchComponent {
  private static count = 0;
  readonly blurId = `heat-blur-${HeatmapPitchComponent.count++}`;
  readonly zones = input<HeatZone[]>([]);
  readonly label = input('Zones occupées sur le terrain');
  readonly cells = computed(() => this.zones().map(({ x, y, intensity }) => ({
    x: x * 1.05, y: y * 0.68,
    // From yellow to red: presence reads against the green without relying on brightness alone.
    colour: `hsl(${Math.round(54 - 50 * intensity)} 96% 54%)`,
    opacity: 0.3 + 0.65 * intensity,
  })));
}
