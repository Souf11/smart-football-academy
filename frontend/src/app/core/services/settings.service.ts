import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { catchError, map, of, throwError } from 'rxjs';
import { getAllPages } from '../api/api-page';
import { AcademySettings, NotificationSettings, ProfileSettings, Season, SecuritySettings } from '../models/settings.model';

const SETTINGS = '/api/v1/settings';
const PREFERENCES = '/api/v1/notifications/preferences';
const SEASONS = '/api/v1/seasons';

type PreferencesResponse = Omit<NotificationSettings, 'email'> & { emailEnabled: boolean };

function fromContact(contact: PreferencesResponse): NotificationSettings {
  return { inApp: contact.inApp, email: contact.emailEnabled, push: contact.push, sms: contact.sms, whatsapp: contact.whatsapp };
}

function ifMissing(error: unknown) {
  return error instanceof HttpErrorResponse && error.status === 404 ? of(null) : throwError(() => error);
}

@Injectable({ providedIn: 'root' })
export class SettingsService {
  private readonly http = inject(HttpClient);

  profile() { return this.http.get<ProfileSettings>(`${SETTINGS}/profile`); }

  saveProfile({ firstName, lastName, language, version }: ProfileSettings) {
    return this.http.put<ProfileSettings>(`${SETTINGS}/profile`, {
      firstName: firstName.trim(), lastName: lastName.trim(), language, version,
    });
  }

  security() { return this.http.get<SecuritySettings>(`${SETTINGS}/security`); }

  preferences() {
    return this.http.get<PreferencesResponse>(PREFERENCES).pipe(map(fromContact), catchError(ifMissing));
  }

  savePreferences(settings: NotificationSettings) {
    return this.http.put<PreferencesResponse>(PREFERENCES, settings).pipe(map(fromContact));
  }

  academy() {
    return this.http.get<AcademySettings>(`${SETTINGS}/academy`).pipe(catchError(ifMissing));
  }

  saveAcademy(settings: AcademySettings) {
    return this.http.put<AcademySettings>(`${SETTINGS}/academy`, { ...settings, name: settings.name.trim() });
  }

  seasons() { return getAllPages<Season>(this.http, SEASONS); }

  saveSeason(season: Omit<Season, 'id' | 'version'> & { version: number | null }, id?: string) {
    const input = { ...season, name: season.name.trim() };
    return id ? this.http.put<Season>(`${SEASONS}/${id}`, input) : this.http.post<Season>(SEASONS, input);
  }
}
