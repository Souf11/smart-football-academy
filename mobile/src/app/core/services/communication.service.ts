import { Injectable, signal } from '@angular/core';
import { Observable, of } from 'rxjs';
import { delay } from 'rxjs/operators';
import { Announcement, AnnouncementChannel, InboxMessage, NewAnnouncementDraft } from '../models/communication.model';

const ANNOUNCEMENTS: Announcement[] = [
  {
    id: 'a1',
    title: "Changement d'horaire jeudi",
    body: 'Séance tactique avancée à 17:30, Terrain B.',
    audienceLabel: 'U15',
    channels: ['push', 'email'],
    sentAtLabel: 'Hier',
  },
  {
    id: 'a2',
    title: 'Rappel cotisation novembre',
    body: 'Échéance fixée au 5 novembre. Reçu PDF envoyé après paiement.',
    audienceLabel: "Toute l'académie",
    channels: ['sms', 'whatsapp'],
    sentAtLabel: '22 oct.',
  },
  {
    id: 'a3',
    title: 'Convocation match du 18 octobre',
    body: 'Rendez-vous à 13:30 au stade.',
    audienceLabel: 'U15',
    channels: ['push'],
    sentAtLabel: '16 oct.',
  },
];

const MESSAGES: InboxMessage[] = [
  { id: 'msg1', authorInitials: 'SB', authorName: 'Parent de Anas Bennani', preview: 'Anas sera absent jeudi, rendez-vous médical.', receivedAtLabel: '1 nouveau', unread: true },
  { id: 'msg2', authorInitials: 'KT', authorName: 'Parent de Omar Tazi', preview: 'Merci pour la convocation.', receivedAtLabel: 'Lun.', unread: false },
];

const AUDIENCES = ["Équipe U15 · joueurs et parents", "Toute l'académie", 'Staff uniquement', 'Équipe U9 · joueurs et parents'];

@Injectable({ providedIn: 'root' })
export class CommunicationService {
  private readonly _announcements = signal<Announcement[]>(ANNOUNCEMENTS);
  private readonly _messages = signal<InboxMessage[]>(MESSAGES);

  readonly announcements = this._announcements.asReadonly();
  readonly messages = this._messages.asReadonly();
  readonly audiences = AUDIENCES;

  listAnnouncements(): Observable<Announcement[]> {
    return of(this._announcements()).pipe(delay(250));
  }

  listMessages(): Observable<InboxMessage[]> {
    return of(this._messages()).pipe(delay(250));
  }

  send(draft: NewAnnouncementDraft): Observable<Announcement> {
    const channels = (Object.keys(draft.channels) as AnnouncementChannel[]).filter((c) => draft.channels[c]);
    const created: Announcement = {
      id: `a-${Date.now()}`,
      title: draft.subject,
      body: draft.message,
      audienceLabel: draft.audience,
      channels,
      sentAtLabel: "À l'instant",
    };
    return of(created).pipe(delay(600));
  }

  pushAnnouncement(announcement: Announcement): void {
    this._announcements.update((list) => [announcement, ...list]);
  }

  markRead(id: string): void {
    this._messages.update((list) => list.map((m) => (m.id === id ? { ...m, unread: false } : m)));
  }
}
