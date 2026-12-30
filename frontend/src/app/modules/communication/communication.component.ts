import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Observable, catchError, finalize, of, switchMap } from 'rxjs';
import { requestError } from '../../core/api/feature-api';
import { Announcement, AnnouncementChannel, InboxMessage, NotificationContact } from '../../core/models/communication.model';
import { AuthService } from '../../core/services/auth.service';
import { CommunicationService } from '../../core/services/communication.service';
import { TeamService } from '../../core/services/team.service';
import { NoticeComponent } from '../../shared/ui/notice/notice.component';
import { LoadingComponent } from '../../shared/ui/loading/loading.component';
import { StatusPillComponent, PillTone } from '../../shared/ui/status-pill/status-pill.component';
import { IconComponent } from '../../shared/ui/icon/icon.component';
import { PageHeaderComponent } from '../../shared/ui/page-header/page-header.component';

const LABELS: Record<AnnouncementChannel, string> = {
  IN_APP: 'Dans l’application', EMAIL: 'E-mail', PUSH: 'Push', SMS: 'SMS', WHATSAPP: 'WhatsApp',
};
const DELIVERY_STATUS = {
  PENDING: 'En attente', RETRY: 'Nouvelle tentative prévue', DELIVERED: 'Remis',
  FAILED: 'Échec', SKIPPED: 'Ignoré', UNSUPPORTED: 'Indisponible',
};

const DELIVERY_TONES: Record<keyof typeof DELIVERY_STATUS, PillTone> = {
  PENDING: 'neutral', RETRY: 'warning', DELIVERED: 'success', FAILED: 'danger', SKIPPED: 'neutral', UNSUPPORTED: 'warning',
};

@Component({
  selector: 'sfa-communication',
  standalone: true,
  imports: [DatePipe, FormsModule, PageHeaderComponent, RouterLink, NoticeComponent, LoadingComponent, StatusPillComponent, IconComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sfa-page-header title="Communication">
      <button class="btn-secondary" type="button" (click)="loadInbox()" [disabled]="inboxLoading()"><sfa-icon name="refresh" [size]="16" /> Actualiser</button>
      @if (canAnnounce() || canMessage()) {
        <button [class]="composeOpen() ? 'btn-secondary' : 'btn-primary'" type="button" [disabled]="!teamId()" [attr.aria-expanded]="composeOpen()" (click)="composeOpen.set(!composeOpen())">
          @if (composeOpen()) { Fermer } @else { <ng-container><sfa-icon name="plus" [size]="16" /> Nouveau message</ng-container> }
        </button>
      }
    </sfa-page-header>

    <sfa-notice [message]="error()" />
    <sfa-notice tone="success" [message]="notice()" />

    <div class="toolbar justify-between">
      <label class="field">Équipe
        <select class="input-field min-w-48" [ngModel]="teamId()" (ngModelChange)="setTeam($event)">
          <option value="" disabled>Choisir une équipe</option>
          @for (team of teams.teams(); track team.id) { <option [value]="team.id">{{ team.name }}</option> }
        </select>
      </label>
      <a routerLink="/parametres" fragment="sec-notifications" class="btn-link">Préférences de notification</a>
    </div>

    @if (composeOpen() && teamId() && (canAnnounce() || canMessage())) {
      <form class="card mb-5 space-y-4" #composer="ngForm" (ngSubmit)="send()">
        <h2 class="section-title">Nouveau message</h2>
        @if (canAnnounce() && canMessage()) {
          <label class="field max-w-xs ">Type
            <select class="input-field" name="kind" [ngModel]="kind()" (ngModelChange)="setKind($event)">
              <option value="announcement">Annonce d’équipe</option><option value="direct">Message direct</option>
            </select>
          </label>
        }
        @if (kind() === 'announcement') {
          <fieldset class="flex flex-wrap gap-x-5 gap-y-2 text-sm">
            <legend class="mb-2 font-medium text-night-900/80">Canaux</legend>
            @for (channel of channels; track channel) {
              <label class="check"><input type="checkbox" [name]="channel" [(ngModel)]="selectedChannels[channel]" /> {{ labels[channel] }}</label>
            }
          </fieldset>
        } @else {
          <label class="field max-w-xs ">Destinataire
            <select class="input-field" name="recipient" [(ngModel)]="recipient" required>
              <option value="">Choisir un contact</option>
              @for (contact of contacts(); track contact.subject) { <option [value]="contact.subject">{{ contactLabel(contact) }}</option> }
            </select>
          </label>
          @if (!contacts().length) { <p class="text-sm text-night-900/70">Aucun contact inscrit pour cette équipe.</p> }
        }
        <label class="field">Objet<input class="input-field" name="subject" [(ngModel)]="subject" maxlength="160" required /></label>
        <label class="field">Message<textarea class="input-field" name="body" [(ngModel)]="body" rows="4" maxlength="10000" required></textarea></label>
        <button class="btn-primary" [disabled]="composer.invalid || busy()" type="submit">{{ busy() ? 'Envoi…' : 'Envoyer' }}</button>
      </form>
    }

    <div class="grid items-start gap-5 lg:grid-cols-2">
      <section class="panel">
        <div class="panel-head"><h2 class="section-title">Boîte de réception</h2></div>
        @if (inboxLoading()) { <div class="p-5"><sfa-loading label="Chargement des messages…" /></div> }
        @else {
          <ul class="divide-y">
            @for (message of inbox(); track message.id) {
              <li>
                <button class="flex w-full items-center gap-3 px-5 py-3 text-left text-sm transition-colors hover:bg-mist focus-visible:outline-offset-[-2px]" type="button" (click)="openMessage(message)" [attr.aria-expanded]="openMessageId() === message.id">
                  <span class="h-2 w-2 shrink-0 rounded-full" [class.bg-pitch]="!message.readAt" aria-hidden="true"></span>
                  <span class="min-w-0 flex-1 break-words" [class.font-semibold]="!message.readAt">{{ message.title }}@if (!message.readAt) { <span class="sr-only"> (non lu)</span> }</span>
                  <span class="shrink-0 text-xs tabular-nums text-night-900/70">{{ message.receivedAt | date:'d MMM, HH:mm' }}</span>
                  <sfa-icon class="text-night-900/50 transition-transform" [class.rotate-180]="openMessageId() === message.id" name="chevron-down" [size]="16" />
                </button>
                @if (openMessageId() === message.id) { <p class="whitespace-pre-wrap break-words pb-4 pl-10 pr-5 text-sm leading-relaxed">{{ message.body }}</p> }
              </li>
            } @empty { <li class="empty">Aucun message reçu.</li> }
          </ul>
        }
      </section>

      <section class="panel">
        <div class="panel-head"><h2 class="section-title">Annonces de l’équipe</h2></div>
        @if (announcementsLoading() || teamsLoading()) { <div class="p-5"><sfa-loading label="Chargement des annonces…" /></div> }
        @else {
          <div class="divide-y">
            @for (announcement of announcements(); track announcement.id) {
              <article class="px-5 py-3.5 text-sm">
                <div class="flex items-baseline justify-between gap-3">
                  <h3 class="font-sans font-semibold tracking-normal">{{ announcement.title }}</h3>
                  <span class="shrink-0 text-xs tabular-nums text-night-900/70">{{ announcement.createdAt | date:'d MMM, HH:mm' }}</span>
                </div>
                <p class="mt-1 whitespace-pre-wrap break-words leading-relaxed text-night-900/80">{{ announcement.body }}</p>
                @if (canManageDelivery(announcement)) {
                  <button type="button" class="btn-link mt-2" [disabled]="busy()" [attr.aria-expanded]="delivery()?.id === announcement.id" (click)="showDeliveries(announcement.id)">
                    {{ delivery()?.id === announcement.id ? 'Masquer la diffusion' : 'Voir la diffusion' }}
                  </button>
                  @if (delivery(); as details) {
                    @if (details.id === announcement.id) {
                      <ul class="mt-2 divide-y">
                        @for (item of details.deliveries; track item.id) {
                          <li class="flex flex-wrap items-center gap-x-3 gap-y-1 py-2">
                            <span class="font-medium">{{ labels[item.channel] }}</span>
                            @if (item.failureReason) { <span class="text-night-900/70">{{ item.failureReason }}</span> }
                            <sfa-status-pill class="ml-auto" [label]="deliveryStatus[item.status]" [tone]="deliveryTones[item.status]" />
                          </li>
                        } @empty { <li class="py-2">Aucun destinataire inscrit.</li> }
                      </ul>
                      @if (canRetry(details)) {
                        <button type="button" class="btn-secondary btn-sm mt-2" [disabled]="busy()" (click)="retry(details.id)">Relancer la diffusion</button>
                      }
                    }
                  }
                }
              </article>
            } @empty { <p class="empty">{{ teamId() ? 'Aucune annonce publiée.' : 'Aucune équipe disponible.' }}</p> }
          </div>
        }
      </section>
    </div>
  `,
})
export class CommunicationComponent {
  private readonly api = inject(CommunicationService);
  private readonly auth = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);
  readonly teams = inject(TeamService);
  readonly error = signal('');
  readonly teamsLoading = signal(true);
  readonly notice = signal('');
  readonly busy = signal(false);
  readonly composeOpen = signal(false);
  readonly inboxLoading = signal(false);
  readonly announcementsLoading = signal(false);
  readonly canAnnounce = computed(() => this.auth.hasAnyRole('admin', 'technical_director', 'coach'));
  readonly canMessage = computed(() => this.auth.hasAnyRole('admin', 'technical_director', 'coach', 'medical', 'parent'));
  readonly teamId = signal('');
  readonly kind = signal<'announcement' | 'direct'>(this.canAnnounce() ? 'announcement' : 'direct');
  private readonly contactQuery = computed(() => this.kind() === 'direct' && this.canMessage() ? this.teamId() : '');
  readonly announcements = signal<Announcement[]>([]);
  readonly inbox = signal<InboxMessage[]>([]);
  readonly contacts = signal<NotificationContact[]>([]);
  readonly openMessageId = signal('');
  readonly delivery = signal<Announcement | null>(null);
  readonly channels = Object.keys(LABELS) as AnnouncementChannel[];
  readonly labels = LABELS;
  readonly deliveryStatus = DELIVERY_STATUS;
  readonly deliveryTones = DELIVERY_TONES;
  selectedChannels: Record<AnnouncementChannel, boolean> = { IN_APP: true, EMAIL: false, PUSH: false, SMS: false, WHATSAPP: false };
  recipient = '';
  subject = '';
  body = '';
  private draftKey = '';
  private draftPayload = '';
  private readonly inboxReload = signal(0);

  constructor() {
    this.teams.list().pipe(finalize(() => this.teamsLoading.set(false)), takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (teams) => this.teamId.set(teams[0]?.id ?? ''),
      error: (error) => this.error.set(requestError(error, 'Impossible de charger les équipes.')),
    });

    toObservable(this.teamId).pipe(
      switchMap((teamId) => {
        this.announcements.set([]);
        if (!teamId) return of([]);
        this.announcementsLoading.set(true);
        return this.api.list(teamId).pipe(
          catchError((error) => { this.error.set(requestError(error, 'Impossible de charger les annonces.')); return of([]); }),
          finalize(() => this.announcementsLoading.set(false)),
        );
      }),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((announcements) => this.announcements.set(announcements));

    toObservable(this.contactQuery).pipe(
      switchMap((teamId) => teamId ? this.api.contacts(teamId).pipe(
        catchError((error) => { this.error.set(requestError(error, 'Impossible de charger les contacts.')); return of([]); }),
      ) : of([])),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((contacts) => this.contacts.set(contacts));

    toObservable(this.inboxReload).pipe(
      switchMap(() => {
        this.inboxLoading.set(true);
        return this.api.inbox().pipe(
          catchError((error) => { this.error.set(requestError(error, 'Impossible de charger les messages.')); return of(this.inbox()); }),
          finalize(() => this.inboxLoading.set(false)),
        );
      }),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((messages) => this.inbox.set(messages));
  }

  setTeam(id: string): void {
    this.contacts.set([]);
    this.recipient = '';
    this.delivery.set(null);
    this.error.set('');
    this.notice.set('');
    this.teamId.set(id);
  }

  setKind(kind: 'announcement' | 'direct'): void {
    this.recipient = '';
    this.kind.set(kind);
  }

  contactLabel(contact: NotificationContact): string {
    return `${contact.parent ? 'Parent' : 'Staff'} · ${contact.subject.slice(0, 8)}`;
  }

  loadInbox(): void { this.inboxReload.update((revision) => revision + 1); }

  openMessage(message: InboxMessage): void {
    this.openMessageId.set(this.openMessageId() === message.id ? '' : message.id);
    if (!message.readAt && this.openMessageId()) {
      this.api.markRead(message.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: (updated) => this.inbox.update((messages) => messages.map((item) => item.id === updated.id ? updated : item)),
        error: (error) => this.error.set(requestError(error, 'Impossible de marquer le message comme lu.')),
      });
    }
  }

  send(): void {
    const subject = this.subject.trim();
    const body = this.body.trim();
    const teamId = this.teamId();
    const channels = this.channels.filter((channel) => this.selectedChannels[channel]);
    const announcement = this.kind() === 'announcement';
    this.notice.set('');
    if (!subject || !body || !(announcement ? teamId && channels.length : this.recipient)) {
      this.error.set('Renseignez le destinataire, le canal et le contenu du message.');
      return;
    }
    const payload = JSON.stringify([announcement, teamId, this.recipient, subject, body, channels]);
    if (this.draftPayload !== payload) {
      this.draftPayload = payload;
      this.draftKey = crypto.randomUUID();
    }
    const request = announcement
      ? this.api.announce(teamId, subject, body, channels, this.draftKey)
      : this.api.message(this.recipient, subject, body, this.draftKey);
    this.commit(request, (created) => {
      if (announcement && this.teamId() === teamId) {
        this.announcements.update((announcements) => [created, ...announcements.filter((item) => item.id !== created.id)]);
      }
      this.notice.set(announcement ? 'Annonce enregistrée. Consultez sa diffusion pour vérifier les remises.' : 'Message enregistré.');
      this.subject = '';
      this.body = '';
      this.draftPayload = '';
      this.composeOpen.set(false);
      this.loadInbox();
    });
  }

  canManageDelivery(announcement: Announcement): boolean {
    return this.auth.hasAnyRole('admin') || this.canAnnounce() && this.auth.currentUser()?.id === announcement.authorSubject;
  }

  canRetry(announcement: Announcement): boolean {
    return announcement.deliveries.some((item) => item.status === 'FAILED' || item.status === 'UNSUPPORTED');
  }

  showDeliveries(id: string): void {
    if (this.delivery()?.id === id) this.delivery.set(null);
    else this.commit(this.api.details(id), (details) => this.delivery.set(details));
  }

  retry(id: string): void { this.commit(this.api.retry(id), (details) => this.delivery.set(details)); }

  private commit<T>(request: Observable<T>, onSuccess: (value: T) => void): void {
    this.error.set('');
    this.busy.set(true);
    request.pipe(finalize(() => this.busy.set(false)), takeUntilDestroyed(this.destroyRef)).subscribe({
      next: onSuccess,
      error: (error) => this.error.set(requestError(error, 'Impossible de terminer cette opération.')),
    });
  }
}
