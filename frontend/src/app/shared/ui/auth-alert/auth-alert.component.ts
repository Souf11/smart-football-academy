import { ChangeDetectionStrategy, Component, Input } from '@angular/core';
import { IconComponent } from '../icon/icon.component';

export type AuthAlertTone = 'error' | 'success';

const TONE_CLASSES: Record<AuthAlertTone, string> = {
  error: 'bg-rose-50 text-rose-600',
  success: 'bg-pitch-50 text-pitch-700',
};

const TONE_ICONS: Record<AuthAlertTone, string> = {
  error: 'alert-circle',
  success: 'check-circle',
};

@Component({
  selector: 'sfa-auth-alert',
  standalone: true,
  imports: [IconComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="flex items-center gap-2 rounded-xl px-4 py-3 text-sm" [class]="TONE_CLASSES[tone]">
      <sfa-icon [name]="TONE_ICONS[tone]" [size]="16" />
      <ng-content></ng-content>
    </div>
  `,
})
export class AuthAlertComponent {
  @Input() tone: AuthAlertTone = 'error';

  readonly TONE_CLASSES = TONE_CLASSES;
  readonly TONE_ICONS = TONE_ICONS;
}
