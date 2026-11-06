export interface ProfileSettings {
  firstName: string;
  lastName: string;
  email: string;
  phone: string;
  language: string;
}

export interface SecuritySettings {
  twoFactorEnabled: boolean;
  passwordUpdatedLabel: string;
  devices: ConnectedDevice[];
}

export interface ConnectedDevice {
  id: string;
  label: string;
  location: string;
  current: boolean;
}

export interface NotificationSettings {
  push: boolean;
  email: boolean;
  sms: boolean;
  whatsapp: boolean;
}

export interface StaffMember {
  id: string;
  name: string;
  role: string;
  teams: string;
  twoFactorEnabled: boolean;
}
