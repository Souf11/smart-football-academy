import { ChangeDetectionStrategy, Component, EventEmitter, Input, Output } from '@angular/core';

@Component({
  selector: 'sfa-toggle-switch',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <button
      type="button"
      role="switch"
      [attr.aria-checked]="checked"
      (click)="toggle.emit()"
      class="relative h-7 w-12 shrink-0 rounded-full transition"
      [class]="checked ? 'bg-pitch' : 'bg-night-900/15'"
    >
      <span
        class="absolute top-1 h-5 w-5 rounded-full bg-white shadow transition-transform"
        [class]="checked ? 'translate-x-6' : 'translate-x-1'"
      ></span>
    </button>
  `,
})
export class ToggleSwitchComponent {
  @Input() checked = false;
  @Output() toggle = new EventEmitter<void>();
}
