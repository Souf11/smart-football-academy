export type AnnouncementChannel = 'IN_APP' | 'EMAIL' | 'PUSH' | 'SMS' | 'WHATSAPP';
export type NotificationKind = 'TEAM_ANNOUNCEMENT' | 'DIRECT_MESSAGE' | 'DOMAIN_REMINDER';

export interface Delivery {
  id: string;
  channel: AnnouncementChannel;
  status: 'PENDING' | 'RETRY' | 'DELIVERED' | 'FAILED' | 'SKIPPED' | 'UNSUPPORTED';
  failureReason: string | null;
}

export interface Announcement {
  id: string;
  teamId: string | null;
  authorSubject: string;
  title: string;
  body: string;
  deliveries: Delivery[];
  createdAt: string;
}

export interface InboxMessage {
  id: string;
  authorSubject: string;
  kind: NotificationKind;
  title: string;
  body: string;
  receivedAt: string;
  readAt: string | null;
}

export interface NotificationContact {
  subject: string;
  staff: boolean;
  parent: boolean;
}
