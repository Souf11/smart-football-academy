export const CHANNEL_LABELS = {
  IN_APP: 'Dans l’application', EMAIL: 'E-mail', PUSH: 'Push', SMS: 'SMS', WHATSAPP: 'WhatsApp',
};
export type AnnouncementChannel = keyof typeof CHANNEL_LABELS;

export interface Announcement {
  id: string;
  title: string;
  body: string;
  createdAt: string;
}

export interface InboxMessage {
  id: string;
  title: string;
  body: string;
  receivedAt: string;
  readAt: string | null;
}
