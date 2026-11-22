import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { getAllPages } from '../../../core/api/api-page';
import { apiErrorMessage } from '../../../core/api/api-error';
import { Player } from '../../../core/models/player.model';
import { Team } from '../../../core/models/team.model';
import { TeamService } from '../../../core/services/team.service';
import { PlayerService } from '../../../core/services/player.service';
import { PageHeaderComponent } from '../../../shared/ui/page-header/page-header.component';

interface Invitation {
  id: string;
  email: string;
  role: string;
  expiresAt: string;
  acceptedAt: string | null;
  revoked: boolean;
}

const INVITATIONS_URL = '/api/v1/invitations';

@Component({
  selector: 'sfa-invitations',
  standalone: true,
  imports: [DatePipe, FormsModule, PageHeaderComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sfa-page-header title="Invitations" />
    <div class="card">
      <h2 class="text-lg font-semibold">Inviter un membre</h2>
      <form class="mt-4 grid gap-4 sm:grid-cols-2" #form="ngForm" (ngSubmit)="create()">
        <label class="grid gap-1 text-sm">
          Adresse e-mail
          <input name="email" type="email" class="input-field" [(ngModel)]="draft.email" maxlength="254" required email />
        </label>
        <label class="grid gap-1 text-sm">
          Rôle
          <select class="input-field" name="role" [(ngModel)]="draft.role">
            @for (role of roles; track role.value) {
              <option [value]="role.value">{{ role.label }}</option>
            }
          </select>
        </label>
        <label class="grid gap-1 text-sm">
          Équipes
          <select class="input-field" name="teams" [(ngModel)]="draft.teamIds" multiple>
            @for (team of teams(); track team.id) {
              <option [value]="team.id">{{ team.name }} · {{ team.season }}</option>
            }
          </select>
        </label>
        @if (draft.role === 'PARENT' || draft.role === 'PLAYER') {
          <label class="grid gap-1 text-sm">
            Joueurs liés
            <select class="input-field" name="players" [(ngModel)]="draft.playerIds" multiple>
              @for (player of players(); track player.id) {
                <option [value]="player.id">{{ player.firstName }} {{ player.lastName }} · {{ player.category }}</option>
              }
            </select>
          </label>
        }
        <div class="sm:col-span-2">
          <button type="submit" class="btn-primary" [disabled]="form.invalid || busy()">Créer le lien</button>
        </div>
      </form>

      @if (link(); as url) {
        <div class="mt-4 border-t border-night-900/10 pt-4">
          <label class="block text-sm font-semibold" for="invitation-url">Lien à partager avec la personne invitée</label>
          <div class="mt-2 flex flex-wrap gap-2">
            <input id="invitation-url" class="input-field flex-1" [value]="url" readonly />
            <button type="button" class="btn-secondary" (click)="copy(url)">{{ copied() ? 'Copié' : 'Copier le lien' }}</button>
          </div>
        </div>
      }
    </div>
    @if (error(); as message) {
      <p role="alert" class="mt-4 text-sm text-red-700">{{ message }}</p>
    }
    <div class="card mt-5 overflow-x-auto">
      <h2 class="text-lg font-semibold">Invitations créées</h2>
      <table class="mt-3 w-full text-left text-sm">
        <thead><tr class="border-b border-night-900/10"><th class="py-2">Adresse e-mail</th><th>Rôle</th><th>Expiration</th><th>État</th><th></th></tr></thead>
        <tbody class="divide-y divide-night-900/10">
          @for (invitation of invitations(); track invitation.id) {
            <tr>
              <td class="py-2">{{ invitation.email }}</td>
              <td>{{ roleLabel(invitation.role) }}</td>
              <td>{{ invitation.expiresAt | date:'dd/MM/yyyy HH:mm' }}</td>
              <td>{{ status(invitation) }}</td>
              <td class="text-right">
                @if (status(invitation) === 'En attente') {
                  <button class="btn-secondary" type="button" [disabled]="busy()" (click)="revoke(invitation)">Révoquer</button>
                }
              </td>
            </tr>
          } @empty {
            <tr><td colspan="5" class="py-4 text-night-900/60">{{ loading() ? 'Chargement…' : 'Aucune invitation.' }}</td></tr>
          }
        </tbody>
      </table>
    </div>
  `,
})
export class InvitationsComponent {
  private readonly http = inject(HttpClient);
  private readonly teamApi = inject(TeamService);
  private readonly playerApi = inject(PlayerService);
  readonly invitations = signal<Invitation[]>([]);
  readonly teams = signal<Team[]>([]);
  readonly players = signal<Player[]>([]);
  readonly link = signal('');
  readonly copied = signal(false);
  readonly busy = signal(false);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly draft = { email: '', role: 'PARENT', teamIds: [] as string[], playerIds: [] as string[] };
  readonly roles = [
    { value: 'ADMIN', label: 'Administrateur' },
    { value: 'TECHNICAL_DIRECTOR', label: 'Directeur technique' },
    { value: 'COACH', label: 'Coach' },
    { value: 'MEDICAL', label: 'Staff médical' },
    { value: 'ANALYST', label: 'Analyste' },
    { value: 'PARENT', label: 'Parent' },
    { value: 'PLAYER', label: 'Joueur' },
  ];

  constructor() {
    void this.load();
  }

  private async load(): Promise<void> {
    try {
      const [invitations, teams, players] = await Promise.all([
        firstValueFrom(getAllPages<Invitation>(this.http, INVITATIONS_URL)),
        firstValueFrom(this.teamApi.list()),
        firstValueFrom(this.playerApi.list()),
      ]);
      this.invitations.set(invitations);
      this.teams.set(teams);
      this.players.set(players);
    } catch (error) {
      this.error.set(apiErrorMessage(error, 'Impossible de charger les invitations.'));
    } finally {
      this.loading.set(false);
    }
  }

  async create(): Promise<void> {
    this.busy.set(true);
    this.error.set('');
    this.link.set('');
    this.copied.set(false);
    try {
      const { acceptancePath, invitation } = await firstValueFrom(this.http.post<{ acceptancePath: string; invitation: Invitation }>(
        INVITATIONS_URL,
        { ...this.draft, email: this.draft.email.trim(), playerIds: ['PARENT', 'PLAYER'].includes(this.draft.role) ? this.draft.playerIds : [] },
      ));
      const path = acceptancePath.replace(/^\/api\/v1\/invitations\/(.+)\/accept$/, '/invitation/$1');
      this.link.set(new URL(path, window.location.origin).toString());
      this.invitations.update((invitations) => [invitation, ...invitations]);
      this.draft.email = '';
    } catch (error) {
      this.error.set(apiErrorMessage(error, 'Impossible de créer l’invitation.'));
    } finally {
      this.busy.set(false);
    }
  }

  async revoke(invitation: Invitation): Promise<void> {
    if (!window.confirm(`Révoquer l’invitation pour ${invitation.email} ?`)) return;
    this.busy.set(true);
    this.error.set('');
    try {
      await firstValueFrom(this.http.delete(`${INVITATIONS_URL}/${invitation.id}`));
      this.invitations.update((items) => items.map((item) => item.id === invitation.id ? { ...item, revoked: true } : item));
    } catch (error) {
      this.error.set(apiErrorMessage(error, 'Impossible de révoquer cette invitation.'));
    } finally {
      this.busy.set(false);
    }
  }

  async copy(link: string): Promise<void> {
    try {
      await navigator.clipboard.writeText(link);
      this.copied.set(true);
    } catch {
      this.error.set('Sélectionnez le lien puis copiez-le.');
    }
  }

  roleLabel(value: string): string {
    return this.roles.find((role) => role.value === value)?.label ?? value;
  }

  status(invitation: Invitation): string {
    if (invitation.acceptedAt) return 'Acceptée';
    if (invitation.revoked) return 'Révoquée';
    return new Date(invitation.expiresAt).getTime() < Date.now() ? 'Expirée' : 'En attente';
  }
}
