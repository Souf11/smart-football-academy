import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Capacitor, PluginListenerHandle } from '@capacitor/core';
import { PushNotifications } from '@capacitor/push-notifications';
import { IonBackButton, IonButtons, IonContent, IonHeader, IonTitle, IonToolbar } from '@ionic/angular/standalone';
import { firstValueFrom, map, tap } from 'rxjs';
import { apiError } from '../../core/api/api';
import { RequestState } from '../../core/api/request-state';
import { NotificationSettings, ProfileSettings, SeasonSettings } from '../../core/models/settings.model';
import { AuthService } from '../../core/services/auth.service';
import { SettingsService } from '../../core/services/settings.service';
import { RequestStatusComponent } from '../../shared/ui/request-status/request-status.component';

const CHANNELS: { key: keyof NotificationSettings; label: string }[] = [
  { key: 'inApp', label: 'Dans l’application' },
  { key: 'email', label: 'E-mail' },
  { key: 'push', label: 'Notifications push' },
  { key: 'sms', label: 'SMS' },
  { key: 'whatsapp', label: 'WhatsApp' },
];

@Component({
  selector: 'sfa-settings',
  standalone: true,
  imports: [FormsModule, IonHeader, IonToolbar, IonTitle, IonButtons, IonBackButton, IonContent, RequestStatusComponent],
  template: `
    <ion-header class="ion-no-border">
      <ion-toolbar color="light">
        <ion-buttons slot="start"><ion-back-button defaultHref="/tabs/plus" text="" /></ion-buttons>
        <ion-title>Paramètres</ion-title>
      </ion-toolbar>
    </ion-header>
    <ion-content>
      <main class="grid gap-4 px-4 py-4">
        <section class="card">
          <h2 class="font-semibold">Profil</h2>
          <sfa-request-status [loading]="profile.loading()" [error]="profile.error()" (retry)="loadProfile()" />
          @if (profile.value(); as account) {
            <form #profileFields="ngForm" class="mt-3 grid gap-3" (ngSubmit)="saveProfile(account)">
              <label class="grid gap-1 text-sm font-semibold">Prénom
                <input class="input-field" name="firstName" required maxlength="100" [(ngModel)]="firstName" />
              </label>
              <label class="grid gap-1 text-sm font-semibold">Nom
                <input class="input-field" name="lastName" required maxlength="100" [(ngModel)]="lastName" />
              </label>
              <label class="grid gap-1 text-sm font-semibold">Langue préférée
                <select class="input-field" name="language" [(ngModel)]="language">
                  <option value="fr">Français</option><option value="ar">العربية</option><option value="en">English</option>
                </select>
              </label>
              @if (account.email) { <p class="text-sm">E-mail · {{ account.email }}</p> }
              @if (account.phone) { <p class="text-sm">Téléphone · {{ account.phone }}</p> }
              <button class="btn-primary" [disabled]="profileFields.invalid || !firstName.trim() || !lastName.trim() || savingProfile()">Enregistrer</button>
              @if (profileError(); as error) { <p class="text-sm text-red-700" role="alert">{{ error }}</p> }
              @if (profileSaved()) { <p class="text-sm text-pitch" role="status">Profil enregistré.</p> }
            </form>
          }
        </section>
        <section class="card">
          <h2 class="font-semibold">Sécurité</h2>
          @if (auth.currentUser()?.staffMfaRequired) {
            <p class="mt-2 text-sm">La vérification en deux étapes est requise pour votre compte.</p>
          }
          <button type="button" class="btn-secondary mt-3" (click)="manage()">Gérer le compte et les sessions</button>
          @if (securityError(); as error) { <p class="mt-2 text-sm text-red-700" role="alert">{{ error }}</p> }
        </section>
        <section class="card">
          <h2 class="font-semibold">Notifications</h2>
          <sfa-request-status [loading]="preferences.loading()" [error]="preferences.error()" (retry)="loadPreferences()" />
          @if (preferences.value(); as prefs) {
            <div class="mt-2 divide-y divide-night-900/10">
              @for (channel of channels; track channel.key) {
                <label class="flex justify-between gap-2 py-3 text-sm">
                  <span>{{ channel.label }}</span>
                  <input type="checkbox" [checked]="prefs[channel.key]"
                    [disabled]="savingPreferences() || (channel.key === 'push' && !native && !prefs.push)"
                    (change)="setPreference(prefs, channel.key, $any($event.target))" />
                </label>
              }
            </div>
            @if (!native) { <p class="text-xs text-night-900/65">Les notifications push s’activent depuis l’application installée.</p> }
          }
          @if (preferenceError(); as error) { <p class="mt-2 text-sm text-red-700" role="alert">{{ error }}</p> }
        </section>
        @if (showSeasons()) {
          <section class="card">
            <h2 class="font-semibold">Saison active</h2>
            <sfa-request-status [loading]="seasons.loading()" [error]="seasons.error()" (retry)="loadSeasons()" />
            @if (seasons.value(); as items) {
              @for (season of items; track season.id) {
                <p class="mt-2 text-sm">{{ season.name }}</p>
              } @empty { <p class="mt-2 text-sm">Aucune saison active.</p> }
            }
          </section>
        }
      </main>
    </ion-content>
  `,
})
export class SettingsPage {
  readonly auth = inject(AuthService);
  private readonly service = inject(SettingsService);
  readonly profile = new RequestState<ProfileSettings>();
  readonly preferences = new RequestState<NotificationSettings>();
  readonly seasons = new RequestState<SeasonSettings[]>();
  readonly channels = CHANNELS;
  readonly native = Capacitor.isNativePlatform();
  readonly savingProfile = signal(false);
  readonly profileError = signal<string | null>(null);
  readonly profileSaved = signal(false);
  readonly preferenceError = signal<string | null>(null);
  readonly savingPreferences = signal(false);
  readonly securityError = signal<string | null>(null);
  firstName = '';
  lastName = '';
  language: ProfileSettings['language'] = 'fr';

  ionViewWillEnter(): void {
    this.loadProfile();
    this.loadPreferences();
    this.loadSeasons();
  }

  loadProfile(): void {
    this.profileSaved.set(false);
    this.profileError.set(null);
    this.profile.load(this.service.profile().pipe(tap((profile) => {
      this.firstName = profile.firstName;
      this.lastName = profile.lastName;
      this.language = profile.language;
    })));
  }

  loadPreferences(): void {
    this.preferenceError.set(null);
    this.preferences.load(this.service.preferences(true));
  }

  showSeasons(): boolean {
    return this.auth.hasRole('admin', 'technical_director', 'coach');
  }

  loadSeasons(): void {
    if (this.showSeasons()) this.seasons.load(this.service.seasons().pipe(map((items) => items.filter((item) => item.active))));
  }

  async saveProfile(profile: ProfileSettings): Promise<void> {
    if (this.savingProfile()) return;
    this.profileSaved.set(false);
    this.profileError.set(null);
    this.savingProfile.set(true);
    try {
      const updated = await firstValueFrom(this.service.saveProfile({
        ...profile, firstName: this.firstName.trim(), lastName: this.lastName.trim(), language: this.language,
      }));
      this.profile.value.set(updated);
      this.profileSaved.set(true);
    } catch (error) {
      this.profileError.set(apiError(error));
    } finally {
      this.savingProfile.set(false);
    }
  }

  async setPreference(prefs: NotificationSettings, key: keyof NotificationSettings, control: HTMLInputElement): Promise<void> {
    if (this.savingPreferences()) return;
    this.savingPreferences.set(true);
    this.preferenceError.set(null);
    try {
      const enabled = control.checked;
      const pushToken = key === 'push' && enabled ? await this.registerPush() : undefined;
      this.preferences.value.set(await firstValueFrom(this.service.savePreferences({ ...prefs, [key]: enabled }, pushToken)));
    } catch (error) {
      control.checked = prefs[key];
      this.preferenceError.set(apiError(error));
    } finally {
      this.savingPreferences.set(false);
    }
  }

  async manage(): Promise<void> {
    this.securityError.set(null);
    try {
      await this.auth.manageAccount();
    } catch (error) {
      this.securityError.set(apiError(error));
    }
  }

  private async registerPush(): Promise<string> {
    let { receive } = await PushNotifications.checkPermissions();
    if (receive === 'prompt' || receive === 'prompt-with-rationale') {
      ({ receive } = await PushNotifications.requestPermissions());
    }
    if (receive !== 'granted') throw new Error('Autorisez les notifications dans les réglages de votre appareil.');

    const listeners: PluginListenerHandle[] = [];
    let timeout: ReturnType<typeof setTimeout> | undefined;
    try {
      return await new Promise<string>((resolve, reject) => {
        timeout = setTimeout(() => reject(new Error('Le service de notifications push n’a pas répondu.')), 15_000);
        void (async () => {
          listeners.push(await PushNotifications.addListener('registration', (token) => resolve(token.value)));
          listeners.push(await PushNotifications.addListener('registrationError', () => reject(new Error('Inscription aux notifications push impossible.'))));
          await PushNotifications.register();
        })().catch(reject);
      });
    } finally {
      clearTimeout(timeout);
      await Promise.allSettled(listeners.map((listener) => listener.remove()));
    }
  }
}
