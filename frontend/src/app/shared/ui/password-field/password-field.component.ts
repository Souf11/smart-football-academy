import { ChangeDetectionStrategy, Component, EventEmitter, Input, Output, forwardRef } from '@angular/core';
import { ControlValueAccessor, NG_VALUE_ACCESSOR } from '@angular/forms';
import { IconComponent } from '../icon/icon.component';

@Component({
  selector: 'sfa-password-field',
  standalone: true,
  imports: [IconComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="relative">
      <sfa-icon name="lock" [size]="17" class="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-night-900/35" />
      <input
        [type]="visible ? 'text' : 'password'"
        [placeholder]="placeholder"
        [autocomplete]="autocomplete"
        class="input-field pl-10"
        [class.pr-10]="showToggle"
        [value]="value"
        [disabled]="disabled"
        (input)="onInput($event)"
        (blur)="onTouched()"
      />
      @if (showToggle) {
        <button
          type="button"
          (click)="toggleVisibility.emit(!visible)"
          class="absolute right-3.5 top-1/2 -translate-y-1/2 text-night-900/40 hover:text-night-900"
        >
          <sfa-icon [name]="visible ? 'eye-off' : 'eye'" [size]="17" />
        </button>
      }
    </div>
  `,
  providers: [{ provide: NG_VALUE_ACCESSOR, useExisting: forwardRef(() => PasswordFieldComponent), multi: true }],
})
export class PasswordFieldComponent implements ControlValueAccessor {
  @Input() placeholder = '';
  @Input() autocomplete = 'current-password';
  @Input() visible = false;
  @Input() showToggle = true;
  @Output() readonly toggleVisibility = new EventEmitter<boolean>();

  value = '';
  disabled = false;

  private onChange: (value: string) => void = () => {};
  onTouched: () => void = () => {};

  onInput(event: Event): void {
    this.value = (event.target as HTMLInputElement).value;
    this.onChange(this.value);
  }

  writeValue(value: string): void {
    this.value = value ?? '';
  }

  registerOnChange(fn: (value: string) => void): void {
    this.onChange = fn;
  }

  registerOnTouched(fn: () => void): void {
    this.onTouched = fn;
  }

  setDisabledState(disabled: boolean): void {
    this.disabled = disabled;
  }
}
