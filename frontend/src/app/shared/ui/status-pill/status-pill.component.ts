import { ChangeDetectionStrategy, Component, Input } from '@angular/core';
import { IconComponent } from '../icon/icon.component';

export type PillTone = 'success' | 'warning' | 'danger' | 'neutral' | 'info';

const TONE_CLASSES: Record<PillTone, string> = {
  success: 'bg-pitch-50 text-pitch-700',
  warning: 'bg-amber-50 text-amber-700',
  danger: 'bg-rose-50 text-rose-600',
  neutral: 'bg-night-900/5 text-night-900/70',
  info: 'bg-sky-50 text-sky-700',
};

@Component({
  selector: 'sfa-status-pill',
  standalone: true,
  imports: [IconComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <span class="pill" [class]="toneClass">
      @if (icon) {
        <sfa-icon [name]="icon" [size]="13" [strokeWidth]="2.4" />
      }
      {{ label }}
    </span>
  `,
})
export class StatusPillComponent {
  @Input() label = '';
  @Input() tone: PillTone = 'neutral';
  @Input() icon?: string;

  get toneClass(): string {
    return TONE_CLASSES[this.tone];
  }
}
