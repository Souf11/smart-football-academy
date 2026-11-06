import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { TeamService } from '../../core/services/team.service';
import { PageHeaderComponent } from '../../shared/ui/page-header/page-header.component';
import { IconComponent } from '../../shared/ui/icon/icon.component';

@Component({
  selector: 'sfa-teams-list',
  standalone: true,
  imports: [CommonModule, FormsModule, PageHeaderComponent, IconComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sfa-page-header eyebrow="Catégories U9 à U19" title="Équipes">
      <div class="relative">
        <select class="input-field appearance-none py-2.5 pr-9" [(ngModel)]="season">
          <option>Saison 2026/27</option>
          <option>Saison 2025/26</option>
        </select>
        <sfa-icon name="chevron-down" [size]="15" class="pointer-events-none absolute right-3.5 top-1/2 -translate-y-1/2 text-night-900/40" />
      </div>
      <button type="button" class="btn-primary">
        <sfa-icon name="plus" [size]="16" />
        Nouvelle équipe
      </button>
    </sfa-page-header>

    <div class="grid grid-cols-1 gap-5 md:grid-cols-2 xl:grid-cols-3">
      @for (team of teamService.teams(); track team.id) {
        <div
          class="rounded-2xl p-6 shadow-card"
          [class]="team.isOwn ? 'bg-night-900 text-white' : 'border border-night-900/5 bg-white text-night-900'"
        >
          <div class="flex items-center gap-3">
            <div
              class="flex h-11 w-11 items-center justify-center rounded-xl font-display text-sm font-bold"
              [class]="team.isOwn ? 'bg-amber-600 text-night-900' : 'bg-night-900 text-white'"
            >
              {{ team.category }}
            </div>
            <div>
              <p class="font-semibold">{{ team.name }}</p>
              <p class="text-sm" [class]="team.isOwn ? 'text-white/60' : 'text-night-900/50'">
                Coach {{ team.coachName }}@if (team.isOwn) {
                  <span> · vous</span>
                }
              </p>
            </div>
          </div>

          <div class="mt-5 border-t pt-4" [class]="team.isOwn ? 'border-white/10' : 'border-night-900/8'">
            <div class="flex items-center justify-between">
              <span class="text-sm" [class]="team.isOwn ? 'text-white/60' : 'text-night-900/50'">Joueurs</span>
              <span class="font-semibold">{{ team.playerCount }}</span>
            </div>
            <div class="mt-2 flex items-center justify-between">
              <span class="text-sm" [class]="team.isOwn ? 'text-white/60' : 'text-night-900/50'">
                {{ team.nextSessionIsMatch ? 'Prochain match' : 'Prochaine séance' }}
              </span>
              <span class="font-semibold">{{ team.nextSessionLabel }}</span>
            </div>
          </div>

          <a
            href="javascript:void(0)"
            class="mt-4 inline-block text-sm font-semibold"
            [class]="team.isOwn ? 'text-amber-600' : 'text-pitch'"
          >
            Voir l'effectif
          </a>
        </div>
      }
    </div>

    <p class="mt-6 text-sm text-night-900/50">
      Chaque coach ne voit que les équipes qui lui sont rattachées. L'administrateur voit toute l'académie.
    </p>
  `,
})
export class TeamsListComponent {
  readonly teamService = inject(TeamService);
  season = 'Saison 2026/27';
}
