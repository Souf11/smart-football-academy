import { ChangeDetectionStrategy, Component, Input } from '@angular/core';

@Component({
  selector: 'sfa-page-header',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="mb-8 flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
      <div>
        @if (eyebrow) {
          <p class="text-sm text-night-900/55">{{ eyebrow }}</p>
        }
        <h1 class="font-display text-[2.6rem] font-extrabold uppercase leading-none tracking-tight text-night-900">
          {{ title }}
        </h1>
      </div>
      <div class="flex shrink-0 items-center gap-3">
        <ng-content />
      </div>
    </div>
  `,
})
export class PageHeaderComponent {
  @Input() eyebrow?: string;
  @Input() title = '';
}
