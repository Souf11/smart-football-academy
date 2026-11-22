import { Component, DestroyRef, inject, output, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { apiError } from '../../../core/api/api';
import { Team } from '../../../core/models/team.model';
import { TeamService } from '../../../core/services/team.service';
import { RequestStatusComponent } from '../request-status/request-status.component';

@Component({
  selector: 'sfa-team-picker',
  standalone: true,
  imports: [RequestStatusComponent],
  template: `
    <sfa-request-status [loading]="loading()" [error]="error()" (retry)="refresh()" />
    @if (teams().length) {
      <label class="grid gap-1 text-sm font-semibold">
        Équipe
        <select class="rounded-lg border border-night-900/20 bg-white px-3 py-2 font-normal"
          [value]="team()?.id ?? ''" (change)="select($any($event.target).value)">
          @for (item of teams(); track item.id) {
            <option [value]="item.id" [selected]="item.id === team()?.id">{{ item.name }} · {{ item.category }}</option>
          }
        </select>
      </label>
    } @else if (!loading() && !error()) {
      <p class="py-2 text-sm text-night-900/65">Aucune équipe disponible.</p>
    }
  `,
})
export class TeamPickerComponent {
  private readonly service = inject(TeamService);
  private readonly destroyRef = inject(DestroyRef);
  readonly teams = signal<Team[]>([]);
  readonly team = signal<Team | null>(null);
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly teamChange = output<Team | null>();

  ngOnInit(): void {
    this.refresh();
  }

  refresh(): void {
    this.loading.set(true);
    this.error.set(null);
    this.service.list().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (teams) => {
        this.teams.set(teams);
        this.select(teams.find((team) => team.id === this.team()?.id)?.id ?? teams[0]?.id);
        this.loading.set(false);
      },
      error: (error) => {
        this.loading.set(false);
        this.error.set(apiError(error));
      },
    });
  }

  select(id?: string): void {
    const selected = this.teams().find((team) => team.id === id) ?? null;
    this.team.set(selected);
    this.teamChange.emit(selected);
  }
}
