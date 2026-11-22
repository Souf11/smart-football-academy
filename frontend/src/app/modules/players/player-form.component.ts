import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { PLAYER_CATEGORIES, PLAYER_FEET, PLAYER_POSITIONS, PlayerInput } from '../../core/models/player.model';
import { Team } from '../../core/models/team.model';

export interface GuardianInput {
  guardianName: string;
  relationship: string;
  phone: string;
}

@Component({
  selector: 'sfa-player-form',
  standalone: true,
  imports: [FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <form class="mt-4 grid gap-4 sm:grid-cols-2" #form="ngForm" (ngSubmit)="save.emit()">
      <label class="grid gap-1 text-sm">Prénom
        <input class="input-field" name="firstName" [(ngModel)]="draft().firstName" maxlength="100" required />
      </label>
      <label class="grid gap-1 text-sm">Nom
        <input class="input-field" name="lastName" [(ngModel)]="draft().lastName" maxlength="100" required />
      </label>
      <label class="grid gap-1 text-sm">Date de naissance
        <input class="input-field" name="birthDate" type="date" [(ngModel)]="draft().birthDate" required />
      </label>
      <label class="grid gap-1 text-sm">Catégorie
        <select class="input-field" name="category" [(ngModel)]="draft().category" required>
          @for (category of categories; track category) { <option [value]="category">{{ category }}</option> }
        </select>
      </label>
      <label class="grid gap-1 text-sm">Numéro de maillot
        <input class="input-field" name="jersey" type="number" min="1" max="99" [(ngModel)]="draft().jerseyNumber" required />
      </label>
      <label class="grid gap-1 text-sm">Poste
        <select class="input-field" name="position" [(ngModel)]="draft().position" required>
          @for (position of positions; track position) { <option [value]="position">{{ position }}</option> }
        </select>
      </label>
      <label class="grid gap-1 text-sm">Pied fort
        <select class="input-field" name="foot" [(ngModel)]="draft().foot" required>
          @for (foot of feet; track foot) { <option [value]="foot">{{ foot }}</option> }
        </select>
      </label>
      @if (guardian(); as parent) {
        <label class="grid gap-1 text-sm">Nom du responsable
          <input class="input-field" name="guardianName" [(ngModel)]="parent.guardianName" maxlength="200" required />
        </label>
        <label class="grid gap-1 text-sm">Lien avec le joueur
          <input class="input-field" name="relationship" [(ngModel)]="parent.relationship" maxlength="30" required />
        </label>
        <label class="grid gap-1 text-sm">Téléphone du responsable
          <input class="input-field" name="phone" type="tel" [(ngModel)]="parent.phone" minlength="7" maxlength="30" required />
        </label>
      } @else {
        <label class="grid gap-1 text-sm">Équipe principale
          <select class="input-field" name="teamId" [(ngModel)]="draft().teamId">
            <option [ngValue]="null">Sans équipe</option>
            @for (team of teams(); track team.id) { <option [ngValue]="team.id">{{ team.name }} · {{ team.season }}</option> }
          </select>
        </label>
      }
      <div class="flex gap-2 sm:col-span-2">
        <button type="submit" class="btn-primary" [disabled]="form.invalid || saving()">Enregistrer</button>
        <button type="button" class="btn-secondary" [disabled]="saving()" (click)="cancel.emit()">Annuler</button>
      </div>
    </form>
  `,
})
export class PlayerFormComponent {
  readonly draft = input.required<PlayerInput>();
  readonly teams = input<Team[]>([]);
  readonly guardian = input<GuardianInput>();
  readonly saving = input(false);
  readonly save = output<void>();
  readonly cancel = output<void>();
  readonly positions = PLAYER_POSITIONS;
  readonly feet = PLAYER_FEET;
  readonly categories = PLAYER_CATEGORIES;
}
