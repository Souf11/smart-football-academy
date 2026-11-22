export interface ProfileSettings {
  firstName: string;
  lastName: string;
  email: string | null;
  phone: string | null;
  language: 'fr' | 'ar' | 'en';
  version: number | null;
}

export interface NotificationSettings {
  inApp: boolean;
  email: boolean;
  push: boolean;
  sms: boolean;
  whatsapp: boolean;
}

export interface SeasonSettings {
  id: string;
  name: string;
  active: boolean;
}
