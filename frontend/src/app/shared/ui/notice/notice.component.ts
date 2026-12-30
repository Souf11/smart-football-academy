import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { IconComponent } from '../icon/icon.component';

@Component({
  selector: 'sfa-notice',
  standalone: true,
  imports: [IconComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (message()) {
      <p class="mb-4 flex items-start gap-2.5 rounded-lg px-4 py-3 text-sm font-medium"
        [class]="tone() === 'error' ? 'bg-rose-50 text-rose-800' : 'bg-pitch-100 text-pitch-700'"
        [attr.role]="tone() === 'error' ? 'alert' : 'status'">
        <sfa-icon class="mt-px" [name]="tone() === 'error' ? 'alert-circle' : 'check-circle'" [size]="18" />
        <span class="min-w-0 break-words">{{ message() }}</span>
      </p>
    }
  `,
})
export class NoticeComponent {
  readonly message = input<string | null | undefined>('');
  readonly tone = input<'error' | 'success'>('error');
}
