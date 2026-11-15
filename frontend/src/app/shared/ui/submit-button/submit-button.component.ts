import { ChangeDetectionStrategy, Component, Input } from '@angular/core';
import { IconComponent } from '../icon/icon.component';

@Component({
  selector: 'sfa-submit-button',
  standalone: true,
  imports: [IconComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <button [type]="type" class="btn-primary w-full" [disabled]="disabled || loading">
      {{ loading ? loadingLabel : label }}
      @if (!loading) {
        <sfa-icon [name]="icon" [size]="16" />
      }
    </button>
  `,
})
export class SubmitButtonComponent {
  @Input() type: 'submit' | 'button' = 'submit';
  @Input() label = '';
  @Input() loadingLabel = '';
  @Input() icon = 'arrow-right';
  @Input() loading = false;
  @Input() disabled = false;
}
