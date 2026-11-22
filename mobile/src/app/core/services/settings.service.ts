import { HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { catchError, map, of, throwError } from 'rxjs';
import { Api } from '../api/api';
import { NotificationSettings, ProfileSettings, SeasonSettings } from '../models/settings.model';

interface PreferencesResponse {
  inApp: boolean;
  emailEnabled: boolean;
  push: boolean;
  sms: boolean;
  whatsapp: boolean;
}

const DEFAULT_PREFERENCES: NotificationSettings = { inApp: true, email: true, push: false, sms: false, whatsapp: false };

function preferencesOf(response: PreferencesResponse): NotificationSettings {
  return { inApp: response.inApp, email: response.emailEnabled, push: response.push, sms: response.sms, whatsapp: response.whatsapp };
}

@Injectable({ providedIn: 'root' })
export class SettingsService {
  private readonly api = inject(Api);

  profile() {
    return this.api.get<ProfileSettings>('/settings/profile');
  }

  saveProfile(profile: ProfileSettings) {
    const { firstName, lastName, language, version } = profile;
    return this.api.put<ProfileSettings>('/settings/profile', { firstName, lastName, language, version });
  }

  preferences(register = false) {
    return this.api.get<PreferencesResponse>('/notifications/preferences').pipe(
      map(preferencesOf),
      catchError((error) => {
        if (!(error instanceof HttpErrorResponse) || error.status !== 404) return throwError(() => error);
        return register ? this.savePreferences(DEFAULT_PREFERENCES) : of({ ...DEFAULT_PREFERENCES });
      }),
    );
  }

  savePreferences(preferences: NotificationSettings, pushToken?: string) {
    return this.api.put<PreferencesResponse>('/notifications/preferences', { ...preferences, pushToken }).pipe(map(preferencesOf));
  }

  seasons() {
    return this.api.list<SeasonSettings>('/seasons');
  }
}
