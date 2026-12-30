import { ChangeDetectionStrategy, Component, Input } from '@angular/core';

@Component({
  selector: 'sfa-page-header',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="mb-5 flex flex-wrap items-center justify-between gap-x-6 gap-y-3">
      <div>
        @if (eyebrow) {
          <p class="text-sm text-night-900/70">{{ eyebrow }}</p>
        }
        <h1 class="font-display text-3xl font-bold leading-tight tracking-normal text-night-900">
          {{ title }}
        </h1>
      </div>
      <div class="flex flex-wrap items-center gap-2">
        <ng-content />
      </div>
    </div>
  `,
})
export class PageHeaderComponent {
  @Input() eyebrow?: string;
  @Input() title = '';
}
