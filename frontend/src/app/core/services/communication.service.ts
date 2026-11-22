import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { getAllPages } from '../api/api-page';
import { Announcement, AnnouncementChannel, InboxMessage, NotificationContact } from '../models/communication.model';

const ANNOUNCEMENTS = '/api/v1/announcements';
const INBOX = '/api/v1/notifications';

@Injectable({ providedIn: 'root' })
export class CommunicationService {
  private readonly http = inject(HttpClient);

  list(teamId: string) { return getAllPages<Announcement>(this.http, ANNOUNCEMENTS, { teamId }); }
  inbox() { return getAllPages<InboxMessage>(this.http, INBOX); }
  markRead(id: string) { return this.http.put<InboxMessage>(`${INBOX}/${id}/read`, {}); }
  contacts(teamId: string) { return this.http.get<NotificationContact[]>(`${INBOX}/contacts`, { params: { teamId } }); }
  details(id: string) { return this.http.get<Announcement>(`${ANNOUNCEMENTS}/${id}`); }
  retry(id: string) { return this.http.post<Announcement>(`${ANNOUNCEMENTS}/${id}/retry`, {}); }

  announce(teamId: string, title: string, body: string, channels: AnnouncementChannel[], operationId: string) {
    return this.http.post<Announcement>(ANNOUNCEMENTS, { teamId, title, body, channels, operationId });
  }

  message(recipientSubject: string, title: string, body: string, operationId: string) {
    return this.http.post<Announcement>(`${INBOX}/messages`, { recipientSubject, title, body, operationId });
  }
}
