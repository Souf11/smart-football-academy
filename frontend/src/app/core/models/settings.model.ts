export type PreferenceLanguage = 'fr' | 'ar' | 'en';

export interface ProfileSettings {
  firstName: string;
  lastName: string;
  email: string | null;
  phone: string | null;
  language: PreferenceLanguage;
  version: number | null;
}

export interface SecuritySettings {
  accountManagementUrl: string;
  staffMfaRequired: boolean;
  authenticationLevel: string;
}

export interface NotificationSettings {
  inApp: boolean;
  email: boolean;
  push: boolean;
  sms: boolean;
  whatsapp: boolean;
}

export interface AcademySettings {
  name: string;
  timezone: string;
  language: PreferenceLanguage;
  rawVideoRetentionDays: number;
  currentSeasonId: string | null;
  version: number | null;
}

export interface Season {
  id: string;
  name: string;
  startsOn: string;
  endsOn: string;
  active: boolean;
  version: number;
}
