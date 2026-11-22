import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { IonBackButton, IonButtons, IonContent, IonHeader, IonTitle, IonToolbar } from '@ionic/angular/standalone';
import { firstValueFrom, switchMap } from 'rxjs';
import { apiError } from '../../core/api/api';
import { operationId } from '../../core/api/operation-id';
import { RequestState } from '../../core/api/request-state';
import { dateLabel, timeLabel } from '../../core/date';
import { Announcement, AnnouncementChannel, CHANNEL_LABELS, InboxMessage } from '../../core/models/communication.model';
import { Team } from '../../core/models/team.model';
import { AuthService } from '../../core/services/auth.service';
import { CommunicationService } from '../../core/services/communication.service';
import { SettingsService } from '../../core/services/settings.service';
import { RequestStatusComponent } from '../../shared/ui/request-status/request-status.component';
import { TeamPickerComponent } from '../../shared/ui/team-picker/team-picker.component';

@Component({
  selector: 'sfa-communication',
  standalone: true,
  imports: [FormsModule, IonHeader, IonToolbar, IonTitle, IonButtons, IonBackButton, IonContent, RequestStatusComponent, TeamPickerComponent],
  template: `
    <ion-header class="ion-no-border">
      <ion-toolbar color="light">
        <ion-buttons slot="start"><ion-back-button defaultHref="/tabs/plus" text="" /></ion-buttons>
        <ion-title>Communication</ion-title>
      </ion-toolbar>
    </ion-header>
    <ion-content>
      <main class="grid gap-4 px-4 py-4">
        <section class="card">
          <h2 class="font-semibold">Messages reçus</h2>
          <sfa-request-status [loading]="inbox.loading()" [error]="inbox.error()" (retry)="ionViewWillEnter()" />
          @if (readError(); as error) { <p class="my-2 text-sm text-red-700" role="alert">{{ error }}</p> }
          @if (inbox.value(); as items) {
            <ul class="mt-2 divide-y divide-night-900/10">
              @for (item of items; track item.id) {
                <li class="py-3">
                  <h3 class="font-semibold">{{ item.title }}</h3>
                  <p class="my-1 whitespace-pre-wrap text-sm">{{ item.body }}</p>
                  <p class="text-xs text-night-900/60">{{ dateLabel(item.receivedAt) }} · {{ timeLabel(item.receivedAt) }}</p>
                  @if (!item.readAt) {
                    <button type="button" class="mt-1 text-sm font-semibold text-pitch" [disabled]="reading()" (click)="markRead(item.id)">Marquer comme lu</button>
                  }
                </li>
              } @empty { <li class="py-2 text-sm">Aucun message reçu.</li> }
            </ul>
          }
        </section>

        <sfa-team-picker (teamChange)="selectTeam($event)" />
        @if (team(); as selected) {
          @if (canPublish()) {
            <form #draft="ngForm" class="card grid gap-3" (ngSubmit)="send()" (change)="sent.set(false)">
              <h2 class="font-semibold">Nouvelle annonce</h2>
              <label class="grid gap-1 text-sm font-semibold">Objet
                <input class="input-field" name="title" [(ngModel)]="title" required maxlength="160" />
              </label>
              <label class="grid gap-1 text-sm font-semibold">Message
                <textarea class="input-field" name="body" [(ngModel)]="body" required maxlength="10000" rows="4"></textarea>
              </label>
              <fieldset class="flex flex-wrap gap-3 text-sm">
                <legend class="mb-1 font-semibold">Canaux d’envoi</legend>
                @for (channel of channels; track channel) {
                  <label class="flex items-center gap-1">
                    <input type="checkbox" [checked]="selectedChannels().includes(channel)" (change)="toggle(channel, $any($event.target).checked)" />
                    {{ channelLabels[channel] }}
                  </label>
                }
              </fieldset>
              <button class="btn-primary" type="submit" [disabled]="draft.invalid || !title.trim() || !body.trim() || !selectedChannels().length || sending()">
                {{ sending() ? 'Publication…' : 'Publier' }}
              </button>
              @if (sent()) { <p class="text-sm text-pitch" role="status">Annonce publiée.</p> }
              @if (sendError(); as error) { <p class="text-sm text-red-700" role="alert">{{ error }}</p> }
            </form>
          }
          <section class="card">
            <h2 class="font-semibold">Annonces · {{ selected.name }}</h2>
            <sfa-request-status [loading]="announcements.loading()" [error]="announcements.error()" (retry)="selectTeam(selected)" />
            @if (announcements.value(); as items) {
              <ul class="mt-2 divide-y divide-night-900/10">
                @for (item of items; track item.id) {
                  <li class="py-3">
                    <h3 class="font-semibold">{{ item.title }}</h3>
                    <p class="my-1 whitespace-pre-wrap text-sm">{{ item.body }}</p>
                    <p class="text-xs text-night-900/60">{{ dateLabel(item.createdAt) }} · {{ timeLabel(item.createdAt) }}</p>
                  </li>
                } @empty { <li class="py-2 text-sm">Aucune annonce publiée.</li> }
              </ul>
            }
          </section>
        }
      </main>
    </ion-content>
  `,
})
export class CommunicationPage {
  private readonly auth = inject(AuthService);
  private readonly service = inject(CommunicationService);
  private readonly settings = inject(SettingsService);
  readonly team = signal<Team | null>(null);
  readonly inbox = new RequestState<InboxMessage[]>();
  readonly announcements = new RequestState<Announcement[]>();
  readonly canPublish = computed(() => this.auth.hasRole('admin', 'technical_director', 'coach'));
  readonly channelLabels = CHANNEL_LABELS;
  readonly channels = Object.keys(CHANNEL_LABELS) as AnnouncementChannel[];
  readonly selectedChannels = signal<AnnouncementChannel[]>(['IN_APP']);
  readonly reading = signal(false);
  readonly readError = signal<string | null>(null);
  readonly sending = signal(false);
  readonly sent = signal(false);
  readonly sendError = signal<string | null>(null);
  readonly dateLabel = dateLabel;
  readonly timeLabel = timeLabel;
  title = '';
  body = '';
  private draft?: { key: string; id: string };

  ionViewWillEnter(): void {
    this.inbox.load(this.settings.preferences(true).pipe(switchMap(() => this.service.inbox())));
  }

  selectTeam(team: Team | null): void {
    this.team.set(team);
    if (team) this.announcements.load(this.service.announcements(team.id));
    else this.announcements.reset();
  }

  toggle(channel: AnnouncementChannel, selected: boolean): void {
    this.selectedChannels.update((current) => selected ? [...current, channel] : current.filter((entry) => entry !== channel));
  }

  async send(): Promise<void> {
    const team = this.team();
    const title = this.title.trim();
    const body = this.body.trim();
    const channels = this.selectedChannels();
    if (!team || !title || !body || !channels.length || this.sending()) return;
    const key = JSON.stringify([team.id, title, body, [...channels].sort()]);
    if (this.draft?.key !== key) this.draft = { key, id: operationId() };
    this.sending.set(true);
    this.sent.set(false);
    this.sendError.set(null);
    try {
      await firstValueFrom(this.service.publish(team.id, title, body, channels, this.draft.id));
      this.draft = undefined;
      this.title = '';
      this.body = '';
      this.sent.set(true);
      if (team.id === this.team()?.id) this.selectTeam(team);
      this.ionViewWillEnter();
    } catch (error) {
      this.sendError.set(apiError(error));
    } finally {
      this.sending.set(false);
    }
  }

  async markRead(id: string): Promise<void> {
    if (this.reading()) return;
    this.reading.set(true);
    this.readError.set(null);
    try {
      const read = await firstValueFrom(this.service.markRead(id));
      this.inbox.value.update((items) => items?.map((item) => item.id === id ? read : item) ?? null);
    } catch (error) {
      this.readError.set(apiError(error));
    } finally {
      this.reading.set(false);
    }
  }
}
