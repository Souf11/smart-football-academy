import { ChangeDetectionStrategy, Component, Input } from '@angular/core';

@Component({
  selector: 'sfa-stat-card',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div
      class="rounded-2xl p-6 shadow-card"
      [class]="dark ? 'bg-night-900 text-white' : 'border border-night-900/5 bg-white'"
    >
      <p class="text-sm" [class]="dark ? 'text-white/70' : 'text-night-900/55'">{{ label }}</p>
      <p
        class="mt-2 font-display text-4xl font-bold"
        [class]="dark ? (accent ? 'text-amber-600' : 'text-white') : 'text-night-900'"
      >
        {{ value }}
      </p>
      @if (sublabel) {
        <p class="mt-1 text-sm" [class]="dark ? 'text-white/60' : 'text-night-900/50'">{{ sublabel }}</p>
      }
      <ng-content />
    </div>
  `,
})
export class StatCardComponent {
  @Input() label = '';
  @Input() value = '';
  @Input() sublabel?: string;
  @Input() dark = false;
  @Input() accent = false;
}
