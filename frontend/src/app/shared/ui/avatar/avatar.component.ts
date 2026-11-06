import { ChangeDetectionStrategy, Component, Input } from '@angular/core';

@Component({
  selector: 'sfa-avatar',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <span
      class="inline-flex shrink-0 items-center justify-center rounded-full font-semibold"
      [style.width.px]="size"
      [style.height.px]="size"
      [style.fontSize.px]="size * 0.38"
      [class]="tone === 'dark' ? 'bg-night-900 text-white' : 'bg-pitch-50 text-pitch-700'"
    >
      {{ initials }}
    </span>
  `,
})
export class AvatarComponent {
  @Input() initials = '';
  @Input() size = 36;
  @Input() tone: 'light' | 'dark' = 'light';
}
