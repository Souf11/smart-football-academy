export type AnnouncementChannel = 'push' | 'email' | 'sms' | 'whatsapp';

export interface Announcement {
  id: string;
  title: string;
  body: string;
  audienceLabel: string;
  channels: AnnouncementChannel[];
  sentAtLabel: string;
}

export interface InboxMessage {
  id: string;
  authorInitials: string;
  authorName: string;
  preview: string;
  receivedAtLabel: string;
  unread: boolean;
}

export interface NewAnnouncementDraft {
  audience: string;
  channels: Record<AnnouncementChannel, boolean>;
  subject: string;
  message: string;
}
