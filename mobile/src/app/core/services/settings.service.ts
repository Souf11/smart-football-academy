import { Injectable, computed, signal } from '@angular/core';
import { Observable, of } from 'rxjs';
import { delay } from 'rxjs/operators';
import { ConnectedDevice, NotificationSettings, ProfileSettings, SecuritySettings, StaffMember } from '../models/settings.model';

const PROFILE: ProfileSettings = {
  firstName: 'Karim',
  lastName: 'B.',
  email: 'karim@exemple.ma',
  phone: '+212 6 12 34 56 78',
  language: 'Français',
};

const DEVICES: ConnectedDevice[] = [{ id: 'd1', label: 'Ordinateur', location: 'Casablanca', current: true }];

const STAFF: StaffMember[] = [
  { id: 's1', name: 'Karim B.', role: 'Coach', teams: 'U15', twoFactorEnabled: true },
  { id: 's2', name: 'Nadia L.', role: 'Coach', teams: 'U9', twoFactorEnabled: true },
  { id: 's3', name: 'Samir H.', role: 'Coach', teams: 'U11', twoFactorEnabled: true },
  { id: 's4', name: 'Direction', role: 'Administrateur', teams: "Toute l'académie", twoFactorEnabled: true },
];

@Injectable({ providedIn: 'root' })
export class SettingsService {
  private readonly _profile = signal<ProfileSettings>(PROFILE);
  private readonly _security = signal<SecuritySettings>({
    twoFactorEnabled: true,
    passwordUpdatedLabel: 'il y a 3 mois',
    devices: DEVICES,
  });
  private readonly _notifications = signal<NotificationSettings>({ push: true, email: true, sms: false, whatsapp: false });
  private readonly _staff = signal<StaffMember[]>(STAFF);
  private readonly _activeSeason = signal('2026/27');

  readonly profile = this._profile.asReadonly();
  readonly security = this._security.asReadonly();
  readonly notifications = this._notifications.asReadonly();
  readonly staff = this._staff.asReadonly();
  readonly activeSeason = this._activeSeason.asReadonly();

  readonly fullName = computed(() => `${this._profile().firstName} ${this._profile().lastName}`);

  saveProfile(patch: Partial<ProfileSettings>): Observable<ProfileSettings> {
    this._profile.update((p) => ({ ...p, ...patch }));
    return of(this._profile()).pipe(delay(400));
  }

  toggleTwoFactor(): void {
    this._security.update((s) => ({ ...s, twoFactorEnabled: !s.twoFactorEnabled }));
  }

  toggleNotification(channel: keyof NotificationSettings): void {
    this._notifications.update((n) => ({ ...n, [channel]: !n[channel] }));
  }

  disconnectOtherDevices(): void {
    this._security.update((s) => ({ ...s, devices: s.devices.filter((d) => d.current) }));
  }
}
