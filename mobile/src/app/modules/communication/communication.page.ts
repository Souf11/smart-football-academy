import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import {
  IonBackButton,
  IonButtons,
  IonCheckbox,
  IonContent,
  IonHeader,
  IonIcon,
  IonTitle,
  IonToolbar,
} from '@ionic/angular/standalone';
import { CommunicationService } from '../../core/services/communication.service';
import { AnnouncementChannel } from '../../core/models/communication.model';
import { AvatarComponent } from '../../shared/ui/avatar/avatar.component';

const CHANNEL_LABELS: Record<AnnouncementChannel, string> = {
  push: 'Push',
  email: 'E-mail',
  sms: 'SMS',
  whatsapp: 'WhatsApp',
};

@Component({
  selector: 'sfa-communication',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    IonHeader,
    IonToolbar,
    IonTitle,
    IonButtons,
    IonBackButton,
    IonContent,
    IonIcon,
    IonCheckbox,
    AvatarComponent,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ion-header class="ion-no-border">
      <ion-toolbar color="light">
        <ion-buttons slot="start">
          <ion-back-button defaultHref="/tabs/plus" text=""></ion-back-button>
        </ion-buttons>
        <ion-title class="font-display text-xl font-bold uppercase">Communication</ion-title>
      </ion-toolbar>
    </ion-header>

    <ion-content [fullscreen]="true">
      <div class="flex flex-col gap-4 px-4 py-4">
        <div class="card">
          <h2 class="mb-3 font-display text-lg font-bold uppercase tracking-wide text-night-900">Nouvelle annonce</h2>

          <div class="flex flex-col gap-3.5">
            <div>
              <label class="mb-1.5 block text-sm font-semibold text-night-900">Destinataires</label>
              <select class="input-field" [(ngModel)]="audience">
                @for (a of communication.audiences; track a) {
                  <option [value]="a">{{ a }}</option>
                }
              </select>
            </div>

            <div>
              <label class="mb-2 block text-sm font-semibold text-night-900">Canaux d'envoi</label>
              <div class="grid grid-cols-2 gap-2.5">
                @for (channel of channels; track channel) {
                  <label
                    class="flex items-center gap-2 rounded-xl border px-3 py-2.5 text-sm font-medium"
                    [class]="channelState[channel] ? 'border-pitch bg-pitch-50 text-pitch-700' : 'border-night-900/12 text-night-900/70'"
                  >
                    <ion-checkbox [checked]="channelState[channel]" (ionChange)="toggleChannel(channel)" color="success" class="scale-90" />
                    {{ channelLabels[channel] }}
                  </label>
                }
              </div>
            </div>

            <input type="text" class="input-field" placeholder="Objet" [(ngModel)]="subject" />
            <textarea rows="5" class="input-field resize-none" placeholder="Écrivez votre message aux familles" [(ngModel)]="message"></textarea>

            @if (sent()) {
              <div class="flex items-center gap-2 rounded-xl bg-pitch-50 px-4 py-3 text-sm text-pitch-700">
                <ion-icon name="checkmark-circle-outline" class="text-base" />
                Annonce envoyée.
              </div>
            }

            <button type="button" class="btn-primary w-full" [disabled]="!subject.trim() || !message.trim() || sending()" (click)="send()">
              {{ sending() ? 'Envoi...' : 'Envoyer' }}
              @if (!sending()) {
                <ion-icon name="send-outline" class="text-base" />
              }
            </button>
          </div>
        </div>

        <div class="card">
          <h2 class="mb-3 font-display text-lg font-bold uppercase tracking-wide text-night-900">Annonces récentes</h2>
          <div class="flex flex-col divide-y divide-night-900/6">
            @for (a of communication.announcements(); track a.id) {
              <div class="py-3">
                <div class="flex items-start justify-between gap-2">
                  <p class="font-semibold text-night-900">{{ a.title }}</p>
                  <span class="shrink-0 whitespace-nowrap text-xs text-night-900/40">{{ a.sentAtLabel }}</span>
                </div>
                <p class="mt-1 text-sm text-night-900/55">{{ a.body }}</p>
              </div>
            }
          </div>
        </div>

        <div class="card mb-6">
          <h2 class="mb-3 font-display text-lg font-bold uppercase tracking-wide text-night-900">Messages</h2>
          <div class="flex flex-col divide-y divide-night-900/6">
            @for (m of communication.messages(); track m.id) {
              <button type="button" (click)="communication.markRead(m.id)" class="flex items-start gap-3 py-3 text-left">
                <sfa-avatar [initials]="m.authorInitials" [size]="34" />
                <div class="min-w-0 flex-1">
                  <p class="font-semibold text-night-900">{{ m.authorName }}</p>
                  <p class="truncate text-sm text-night-900/55">{{ m.preview }}</p>
                </div>
                @if (m.unread) {
                  <span class="shrink-0 rounded-full bg-night-900 px-2 py-1 text-[10px] font-semibold text-white">{{ m.receivedAtLabel }}</span>
                }
              </button>
            }
          </div>
        </div>
      </div>
    </ion-content>
  `,
})
export class CommunicationPage {
  readonly communication = inject(CommunicationService);
  readonly channels: AnnouncementChannel[] = ['push', 'email', 'sms', 'whatsapp'];
  readonly channelLabels = CHANNEL_LABELS;

  audience = this.communication.audiences[0];
  channelState: Record<AnnouncementChannel, boolean> = { push: true, email: true, sms: false, whatsapp: false };
  subject = '';
  message = '';
  sending = signal(false);
  sent = signal(false);

  toggleChannel(channel: AnnouncementChannel): void {
    this.channelState[channel] = !this.channelState[channel];
  }

  send(): void {
    if (!this.subject.trim() || !this.message.trim() || this.sending()) return;
    this.sending.set(true);
    this.sent.set(false);

    this.communication
      .send({ audience: this.audience, channels: { ...this.channelState }, subject: this.subject, message: this.message })
      .subscribe((announcement) => {
        this.communication.pushAnnouncement(announcement);
        this.sending.set(false);
        this.sent.set(true);
        this.subject = '';
        this.message = '';
      });
  }
}
