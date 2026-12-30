import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

@Component({
  selector: 'sfa-loading',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div role="status">
      <span class="sr-only">{{ label() }}</span>
      <div class="space-y-5 py-1" aria-hidden="true">
        @for (row of lines(); track row) {
          <div class="flex items-center gap-4">
            <div class="skeleton h-4 flex-1" [style.maxWidth.%]="58 - (row % 3) * 12"></div>
            <div class="skeleton ml-auto h-4 w-16"></div>
          </div>
        }
      </div>
    </div>
  `,
})
export class LoadingComponent {
  readonly label = input('Chargement…');
  readonly rows = input(4);
  readonly lines = computed(() => Array.from({ length: this.rows() }, (_, row) => row));
}
