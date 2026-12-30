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
import { NoticeComponent } from '../../../shared/ui/notice/notice.component';
import { LoadingComponent } from '../../../shared/ui/loading/loading.component';
import { StatusPillComponent, PillTone } from '../../../shared/ui/status-pill/status-pill.component';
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
  imports: [DatePipe, FormsModule, PageHeaderComponent, NoticeComponent, LoadingComponent, StatusPillComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sfa-page-header title="Invitations" />
    <sfa-notice [message]="error()" />
    <div class="card">
      <h2 class="section-title">Inviter un membre</h2>
      <form class="mt-4 grid gap-4 sm:grid-cols-2" #form="ngForm" (ngSubmit)="create()">
        <label class="field">
          Adresse e-mail
          <input name="email" type="email" class="input-field" [(ngModel)]="draft.email" maxlength="254" required email />
        </label>
        <label class="field">
          Rôle
          <select class="input-field" name="role" [(ngModel)]="draft.role">
            @for (role of roles; track role.value) {
              <option [value]="role.value">{{ role.label }}</option>
            }
          </select>
        </label>
        <fieldset class="field">
          <legend>Équipes</legend>
          <div class="mt-1.5 max-h-44 divide-y overflow-y-auto rounded-lg border border-night-900/20 px-3">
            @for (item of teams(); track item.id) {
              <label class="check py-2"><input type="checkbox" name="teams" [checked]="draft.teamIds.includes(item.id)" (change)="toggle(draft.teamIds, item.id)" /> {{ item.name }} · {{ item.season }}</label>
            } @empty { <p class="py-2 font-normal">{{ loading() ? 'Chargement…' : 'Aucune équipe.' }}</p> }
          </div>
        </fieldset>
        @if (draft.role === 'PARENT' || draft.role === 'PLAYER') {
          <fieldset class="field">
          <legend>Joueurs liés</legend>
          <div class="mt-1.5 max-h-44 divide-y overflow-y-auto rounded-lg border border-night-900/20 px-3">
            @for (item of players(); track item.id) {
              <label class="check py-2"><input type="checkbox" name="players" [checked]="draft.playerIds.includes(item.id)" (change)="toggle(draft.playerIds, item.id)" /> {{ item.firstName }} {{ item.lastName }} · {{ item.category }}</label>
            } @empty { <p class="py-2 font-normal">{{ loading() ? 'Chargement…' : 'Aucun joueur.' }}</p> }
          </div>
        </fieldset>
        }
        <div class="sm:col-span-2">
          <button type="submit" class="btn-primary" [disabled]="form.invalid || busy()">Créer le lien</button>
        </div>
      </form>

      @if (link(); as url) {
        <div class="mt-4 border-t border-night-900/10 pt-4">
          <label class="field" for="invitation-url">Lien à partager avec la personne invitée</label>
          <div class="mt-2 flex flex-wrap gap-2">
            <input id="invitation-url" class="input-field flex-1" [value]="url" readonly />
            <button type="button" class="btn-secondary" (click)="copy(url)">{{ copied() ? 'Copié' : 'Copier le lien' }}</button>
          </div>
        </div>
      }
    </div>
    <section class="panel mt-5">
      <div class="panel-head"><h2 class="section-title">Invitations créées</h2></div>
      @if (loading()) { <div class="p-5"><sfa-loading /></div> }
      @else if (!invitations().length) { <p class="empty">Aucune invitation.</p> }
      @else {
        <table class="data-table">
          <thead><tr><th>Adresse e-mail</th><th class="hidden md:table-cell">Rôle</th><th class="hidden lg:table-cell">Expiration</th><th class="hidden sm:table-cell">État</th><th><span class="sr-only">Actions</span></th></tr></thead>
          <tbody>
            @for (invitation of invitations(); track invitation.id) {
              <tr>
                <td class="break-all">
                  <span class="font-semibold">{{ invitation.email }}</span>
                  <span class="block text-xs text-night-900/70 md:hidden">{{ roleLabel(invitation.role) }}<span class="sm:hidden">, {{ status(invitation) }}</span></span>
                </td>
                <td class="hidden md:table-cell">{{ roleLabel(invitation.role) }}</td>
                <td class="hidden whitespace-nowrap tabular-nums lg:table-cell">{{ invitation.expiresAt | date:'d MMM yyyy, HH:mm' }}</td>
                <td class="hidden sm:table-cell"><sfa-status-pill [label]="status(invitation)" [tone]="tones[status(invitation)]" /></td>
                <td class="text-right">
                  @if (status(invitation) === 'En attente') {
                    <button class="btn-link-danger" type="button" [disabled]="busy()" [attr.aria-label]="'Révoquer l’invitation pour ' + invitation.email" (click)="revoke(invitation)">Révoquer</button>
                  }
                </td>
              </tr>
            }
          </tbody>
        </table>
      }
    </section>
  `,
})
export class InvitationsComponent {
  private readonly http = inject(HttpClient);
  private readonly teamApi = inject(TeamService);
  private readonly playerApi = inject(PlayerService);
  readonly invitations = signal<Invitation[]>([]);
  readonly teams = signal<Team[]>([]);
  readonly players = signal<Player[]>([]);
  readonly tones: Record<string, PillTone> = { 'Acceptée': 'success', 'En attente': 'warning', 'Expirée': 'neutral', 'Révoquée': 'neutral' };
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

  toggle(ids: string[], id: string): void {
    const index = ids.indexOf(id);
    if (index < 0) ids.push(id);
    else ids.splice(index, 1);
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
