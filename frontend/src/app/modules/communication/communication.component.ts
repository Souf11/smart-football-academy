import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { CommunicationService } from '../../core/services/communication.service';
import { AnnouncementChannel } from '../../core/models/communication.model';
import { PageHeaderComponent } from '../../shared/ui/page-header/page-header.component';
import { IconComponent } from '../../shared/ui/icon/icon.component';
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
  imports: [CommonModule, FormsModule, PageHeaderComponent, IconComponent, AvatarComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sfa-page-header eyebrow="Annonces et messagerie" title="Communication" />

    <div class="grid grid-cols-1 gap-6 xl:grid-cols-5">
      <div class="card xl:col-span-3">
        <h2 class="mb-5 font-display text-xl font-bold uppercase tracking-wide text-night-900">Nouvelle annonce</h2>

        <div class="flex flex-col gap-5">
          <div>
            <label class="mb-1.5 block text-sm font-semibold text-night-900">Destinataires</label>
            <div class="relative">
              <select class="input-field appearance-none pr-9" [(ngModel)]="audience">
                @for (a of communication.audiences; track a) {
                  <option [value]="a">{{ a }}</option>
                }
              </select>
              <sfa-icon name="chevron-down" [size]="15" class="pointer-events-none absolute right-3.5 top-1/2 -translate-y-1/2 text-night-900/40" />
            </div>
          </div>

          <div>
            <label class="mb-2 block text-sm font-semibold text-night-900">Canaux d'envoi</label>
            <div class="grid grid-cols-2 gap-3">
              @for (channel of channels; track channel) {
                <label
                  class="flex cursor-pointer items-center gap-2.5 rounded-xl border px-4 py-3 text-sm font-medium transition"
                  [class]="channelState[channel] ? 'border-pitch bg-pitch-50 text-pitch-700' : 'border-night-900/12 text-night-900/70'"
                >
                  <input type="checkbox" class="h-4 w-4 rounded border-night-900/25 text-pitch focus:ring-pitch" [(ngModel)]="channelState[channel]" [ngModelOptions]="{ standalone: true }" />
                  {{ channelLabels[channel] }}
                </label>
              }
            </div>
          </div>

          <div>
            <label class="mb-1.5 block text-sm font-semibold text-night-900">Objet</label>
            <input type="text" class="input-field" placeholder="Ex. Convocation match de samedi" [(ngModel)]="subject" />
          </div>

          <div>
            <label class="mb-1.5 block text-sm font-semibold text-night-900">Message</label>
            <textarea rows="6" class="input-field resize-none" placeholder="Écrivez votre message aux familles" [(ngModel)]="message"></textarea>
          </div>

          @if (sent()) {
            <div class="flex items-center gap-2 rounded-xl bg-pitch-50 px-4 py-3 text-sm text-pitch-700">
              <sfa-icon name="check-circle" [size]="16" />
              Annonce envoyée aux familles concernées.
            </div>
          }

          <div class="flex justify-end gap-3">
            <button type="button" class="btn-secondary">Programmer</button>
            <button type="button" class="btn-primary" [disabled]="!subject.trim() || !message.trim() || sending()" (click)="send()">
              {{ sending() ? 'Envoi...' : 'Envoyer' }}
              @if (!sending()) {
                <sfa-icon name="send" [size]="15" />
              }
            </button>
          </div>
        </div>
      </div>

      <div class="flex flex-col gap-6 xl:col-span-2">
        <div class="card">
          <h2 class="mb-4 font-display text-xl font-bold uppercase tracking-wide text-night-900">Annonces récentes</h2>
          <div class="flex flex-col divide-y divide-night-900/6">
            @for (a of communication.announcements(); track a.id) {
              <div class="py-3.5">
                <div class="flex items-start justify-between gap-3">
                  <p class="font-semibold text-night-900">{{ a.title }}</p>
                  <span class="whitespace-nowrap text-xs text-night-900/40">{{ a.sentAtLabel }}</span>
                </div>
                <p class="mt-1 text-sm text-night-900/55">{{ a.body }}</p>
                <div class="mt-2 flex flex-wrap gap-1.5">
                  <span class="pill bg-night-900/5 text-night-900/60">{{ a.audienceLabel }}</span>
                  @for (c of a.channels; track c) {
                    <span class="pill bg-pitch-50 text-pitch-700">{{ channelLabels[c] }}</span>
                  }
                </div>
              </div>
            }
          </div>
        </div>

        <div class="card">
          <h2 class="mb-4 font-display text-xl font-bold uppercase tracking-wide text-night-900">Messages</h2>
          <div class="flex flex-col divide-y divide-night-900/6">
            @for (m of communication.messages(); track m.id) {
              <button type="button" (click)="communication.markRead(m.id)" class="flex items-start gap-3 py-3.5 text-left">
                <sfa-avatar [initials]="m.authorInitials" [size]="36" />
                <div class="min-w-0 flex-1">
                  <p class="font-semibold text-night-900">{{ m.authorName }}</p>
                  <p class="truncate text-sm text-night-900/55">{{ m.preview }}</p>
                </div>
                @if (m.unread) {
                  <span class="whitespace-nowrap rounded-full bg-night-900 px-2.5 py-1 text-[11px] font-semibold text-white">{{ m.receivedAtLabel }}</span>
                } @else {
                  <span class="whitespace-nowrap text-xs text-night-900/40">{{ m.receivedAtLabel }}</span>
                }
              </button>
            }
          </div>
        </div>
      </div>
    </div>
  `,
})
export class CommunicationComponent {
  readonly communication = inject(CommunicationService);
  readonly channels: AnnouncementChannel[] = ['push', 'email', 'sms', 'whatsapp'];
  readonly channelLabels = CHANNEL_LABELS;

  audience = this.communication.audiences[0];
  channelState: Record<AnnouncementChannel, boolean> = { push: true, email: true, sms: false, whatsapp: false };
  subject = '';
  message = '';
  sending = signal(false);
  sent = signal(false);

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
