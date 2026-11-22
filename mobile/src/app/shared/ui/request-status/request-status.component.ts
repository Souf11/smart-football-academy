import { Component, input, output } from '@angular/core';

@Component({
  selector: 'sfa-request-status',
  standalone: true,
  template: `
    @if (loading()) {
      <p class="py-3 text-sm text-night-900/65" role="status">Chargement…</p>
    }
    @if (error(); as message) {
      <div class="my-3 flex flex-wrap items-center gap-2 text-sm" role="alert">
        <p class="text-red-700">{{ message }}</p>
        <button type="button" class="btn-secondary px-3 py-1.5" (click)="retry.emit()">Réessayer</button>
      </div>
    }
  `,
})
export class RequestStatusComponent {
  readonly loading = input(false);
  readonly error = input<string | null>(null);
  readonly retry = output<void>();
}
