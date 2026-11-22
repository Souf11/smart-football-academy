import { Injectable, inject } from '@angular/core';
import { Api } from '../api/api';
import { Announcement, AnnouncementChannel, InboxMessage } from '../models/communication.model';

@Injectable({ providedIn: 'root' })
export class CommunicationService {
  private readonly api = inject(Api);

  inbox() {
    return this.api.list<InboxMessage>('/notifications');
  }

  announcements(teamId: string) {
    return this.api.list<Announcement>('/announcements', { teamId });
  }

  publish(teamId: string, title: string, body: string, channels: AnnouncementChannel[], operationId: string) {
    return this.api.post<Announcement>('/announcements', { operationId, teamId, title, body, channels });
  }

  markRead(id: string) {
    return this.api.put<InboxMessage>(`/notifications/${id}/read`);
  }
}
