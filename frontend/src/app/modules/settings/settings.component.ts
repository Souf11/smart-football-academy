import { AfterViewInit, ChangeDetectionStrategy, Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Observable, finalize } from 'rxjs';
import { localDate, requestError, shortDate } from '../../core/api/feature-api';
import { AcademySettings, NotificationSettings, ProfileSettings, Season, SecuritySettings } from '../../core/models/settings.model';
import { AuthService } from '../../core/services/auth.service';
import { SettingsService } from '../../core/services/settings.service';
import { PageHeaderComponent } from '../../shared/ui/page-header/page-header.component';

type SeasonDraft = Omit<Season, 'id' | 'version'> & { id?: string; version: number | null };

const NOTIFICATIONS: { key: keyof NotificationSettings; label: string }[] = [
  { key: 'inApp', label: 'Dans l’application' }, { key: 'email', label: 'E-mail' },
  { key: 'push', label: 'Push (appareil enregistré)' }, { key: 'sms', label: 'SMS' }, { key: 'whatsapp', label: 'WhatsApp' },
];

const LANGUAGES = [{ value: 'fr', label: 'Français' }, { value: 'ar', label: 'Arabe' }, { value: 'en', label: 'Anglais' }];

@Component({
  selector: 'sfa-settings',
  standalone: true,
  imports: [FormsModule, PageHeaderComponent, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sfa-page-header title="Paramètres">
      @if (isAdmin) { <a class="btn-secondary" routerLink="/invitations">Gérer les invitations</a> }
    </sfa-page-header>
    @if (error()) { <p class="mb-4 text-sm text-rose-700" role="alert">{{ error() }}</p> }
    @if (notice()) { <p class="mb-4 text-sm text-pitch-700" role="status">{{ notice() }}</p> }

    <div class="space-y-4">
      <section class="card" id="sec-profil">
        <h2 class="mb-4 font-display text-xl font-bold">Profil</h2>
        @if (profile(); as draft) {
          <form #profileForm="ngForm" class="grid gap-3 sm:grid-cols-2" (ngSubmit)="saveProfile(draft)">
            <label class="text-sm font-semibold">Prénom
              <input class="input-field mt-1" name="firstName" [(ngModel)]="draft.firstName" maxlength="100" required />
            </label>
            <label class="text-sm font-semibold">Nom
              <input class="input-field mt-1" name="lastName" [(ngModel)]="draft.lastName" maxlength="100" required />
            </label>
            <label class="text-sm font-semibold">Adresse e-mail<input class="input-field mt-1" [value]="draft.email ?? ''" type="email" readonly /></label>
            <label class="text-sm font-semibold">Téléphone<input class="input-field mt-1" [value]="draft.phone ?? ''" type="tel" readonly /></label>
            <label class="text-sm font-semibold">Langue préférée
              <select class="input-field mt-1" name="language" [(ngModel)]="draft.language">
                @for (language of languages; track language.value) { <option [value]="language.value">{{ language.label }}</option> }
              </select>
            </label>
            <button class="btn-primary self-end justify-self-start" type="submit" [disabled]="profileForm.invalid || busy()">Enregistrer le profil</button>
          </form>
        } @else { <p class="text-sm text-night-900/65">{{ profileLoading() ? 'Chargement du profil…' : 'Le profil est indisponible.' }}</p> }
      </section>

      <section class="card" id="sec-securite">
        <h2 class="mb-4 font-display text-xl font-bold">Sécurité</h2>
        @if (security(); as account) {
          <p class="mb-3 text-sm text-night-900/65">
            Gérez votre mot de passe, vos coordonnées, vos méthodes de vérification et vos sessions dans votre compte.
          </p>
          @if (account.staffMfaRequired) { <p class="mb-3 text-sm">La vérification en deux étapes est obligatoire pour votre compte.</p> }
          <a class="btn-secondary inline-flex" [href]="account.accountManagementUrl" target="_blank" rel="noopener noreferrer">Gérer mon compte</a>
        } @else { <p class="text-sm text-night-900/65">{{ securityLoading() ? 'Chargement…' : 'La gestion du compte est indisponible.' }}</p> }
      </section>

      <section class="card scroll-mt-20" id="sec-notifications">
        <h2 class="mb-4 font-display text-xl font-bold">Notifications</h2>
        @if (preferences(); as draft) {
          @if (!preferencesRegistered()) {
            <p class="mb-3 text-sm text-night-900/65">Enregistrez vos préférences pour recevoir des messages et apparaître dans l’annuaire selon votre rôle.</p>
          }
          <form class="space-y-3" (ngSubmit)="savePreferences(draft)">
            <div class="grid gap-2 sm:grid-cols-2">
              @for (channel of notifications; track channel.key) {
                <label class="flex items-center gap-2 py-1 text-sm"><input type="checkbox" [name]="channel.key" [(ngModel)]="draft[channel.key]" /> {{ channel.label }}</label>
              }
            </div>
            <button class="btn-primary" type="submit" [disabled]="busy()">Enregistrer les notifications</button>
          </form>
        } @else { <p class="text-sm text-night-900/65">{{ preferencesLoading() ? 'Chargement…' : 'Les préférences sont indisponibles.' }}</p> }
      </section>

      @if (canManageAcademy) {
        <section class="card" id="sec-academie">
          <h2 class="mb-4 font-display text-xl font-bold">Académie et saisons</h2>
          @if (academy(); as draft) {
            <form #academyForm="ngForm" class="grid gap-3 sm:grid-cols-2" (ngSubmit)="saveAcademy(draft)">
              <label class="text-sm font-semibold">Nom de l’académie
                <input class="input-field mt-1" name="academy" [(ngModel)]="draft.name" maxlength="120" required [readonly]="!isAdmin" />
              </label>
              <label class="text-sm font-semibold">Fuseau horaire
                <input class="input-field mt-1" name="timezone" [(ngModel)]="draft.timezone" placeholder="Africa/Casablanca" maxlength="50" required [readonly]="!isAdmin" />
              </label>
              <label class="text-sm font-semibold">Langue
                <select class="input-field mt-1" name="academyLanguage" [(ngModel)]="draft.language" [disabled]="!isAdmin">
                  @for (language of languages; track language.value) { <option [value]="language.value">{{ language.label }}</option> }
                </select>
              </label>
              <label class="text-sm font-semibold">Conservation des vidéos (jours)
                <input class="input-field mt-1" name="retention" type="number" min="1" max="3650" step="1" [(ngModel)]="draft.rawVideoRetentionDays" required [readonly]="!isAdmin" />
              </label>
              <label class="text-sm font-semibold">Saison courante
                <select class="input-field mt-1" name="currentSeason" [(ngModel)]="draft.currentSeasonId" [disabled]="!isAdmin">
                  <option [ngValue]="null">Aucune</option>
                  @for (season of seasons(); track season.id) { <option [ngValue]="season.id">{{ season.name }}</option> }
                </select>
              </label>
              @if (isAdmin) {
                <button class="btn-primary self-end justify-self-start" type="submit" [disabled]="academyForm.invalid || busy()">Enregistrer l’académie</button>
              }
            </form>
          } @else { <p class="text-sm text-night-900/65">{{ academyLoading() ? 'Chargement…' : 'Les paramètres de l’académie sont indisponibles.' }}</p> }

          <div class="mt-6 flex items-center justify-between gap-2 border-t pt-4">
            <h3 class="font-semibold">Saisons</h3>
            @if (isAdmin) { <button class="btn-secondary" type="button" [disabled]="busy()" (click)="editSeason()">Créer une saison</button> }
          </div>
          @if (seasonForm(); as draft) {
            <form class="my-3 grid gap-3 sm:grid-cols-2" #editor="ngForm" (ngSubmit)="saveSeason(draft)">
              <label class="text-sm font-semibold">Nom<input class="input-field mt-1" name="seasonName" [(ngModel)]="draft.name" maxlength="40" required /></label>
              <label class="flex items-center gap-2 self-end py-2 text-sm"><input name="activeSeason" type="checkbox" [(ngModel)]="draft.active" /> Saison active</label>
              <label class="text-sm font-semibold">Début<input class="input-field mt-1" name="startsOn" type="date" [(ngModel)]="draft.startsOn" required /></label>
              <label class="text-sm font-semibold">Fin<input class="input-field mt-1" name="endsOn" type="date" [(ngModel)]="draft.endsOn" required /></label>
              <div class="flex gap-2">
                <button class="btn-primary" type="submit" [disabled]="editor.invalid || busy()">Enregistrer</button>
                <button class="btn-secondary" type="button" [disabled]="busy()" (click)="seasonForm.set(null)">Fermer</button>
              </div>
            </form>
          }
          <ul class="mt-2 divide-y text-sm">
            @for (season of seasons(); track season.id) {
              <li class="flex flex-wrap items-center justify-between gap-3 py-2">
                <span><strong>{{ season.name }}</strong> · {{ dateLabel(season.startsOn) }} – {{ dateLabel(season.endsOn) }}{{ season.active ? ' · Active' : '' }}</span>
                @if (isAdmin) { <button class="font-semibold text-pitch-700" type="button" (click)="editSeason(season)" [disabled]="busy()">Modifier</button> }
              </li>
            } @empty { <li class="py-2 text-night-900/65">{{ seasonsLoading() ? 'Chargement des saisons…' : 'Aucune saison configurée.' }}</li> }
          </ul>
        </section>
      }
    </div>
  `,
})
export class SettingsComponent implements AfterViewInit {
  private readonly api = inject(SettingsService);
  private readonly auth = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly route = inject(ActivatedRoute);
  readonly isAdmin = this.auth.hasAnyRole('admin');
  readonly canManageAcademy = this.auth.hasAnyRole('admin', 'technical_director');
  readonly busy = signal(false);
  readonly notice = signal('');
  readonly error = signal('');
  readonly profileLoading = signal(true);
  readonly securityLoading = signal(true);
  readonly preferencesLoading = signal(true);
  readonly academyLoading = signal(true);
  readonly seasonsLoading = signal(true);
  readonly profile = signal<ProfileSettings | null>(null);
  readonly security = signal<SecuritySettings | null>(null);
  readonly preferencesRegistered = signal(false);
  readonly preferences = signal<NotificationSettings | null>(null);
  readonly academy = signal<AcademySettings | null>(null);
  readonly seasons = signal<Season[]>([]);
  readonly seasonForm = signal<SeasonDraft | null>(null);
  readonly languages = LANGUAGES;
  readonly notifications = NOTIFICATIONS;
  readonly dateLabel = shortDate;

  constructor() {
    this.load(this.api.profile(), this.profileLoading, (profile) => this.profile.set(profile));
    this.load(this.api.security(), this.securityLoading, (security) => this.security.set(security));
    this.load(this.api.preferences(), this.preferencesLoading, (settings) => {
      this.preferencesRegistered.set(settings !== null);
      this.preferences.set(settings ?? { inApp: true, email: false, push: false, sms: false, whatsapp: false });
    });
    if (this.canManageAcademy) {
      this.load(this.api.academy(), this.academyLoading, (academy) => this.academy.set(academy ?? (
        this.isAdmin ? { name: '', timezone: 'Africa/Casablanca', language: 'fr', rawVideoRetentionDays: 90, currentSeasonId: null, version: null } : null
      )));
      this.load(this.api.seasons(), this.seasonsLoading, (seasons) => this.seasons.set(seasons));
    }
  }

  ngAfterViewInit(): void {
    const fragment = this.route.snapshot.fragment;
    if (fragment) requestAnimationFrame(() => document.getElementById(fragment)?.scrollIntoView());
  }

  saveProfile(draft: ProfileSettings): void {
    if (!draft.firstName.trim() || !draft.lastName.trim()) {
      this.error.set('Le prénom et le nom sont requis.');
      return;
    }
    this.save(this.api.saveProfile(draft), 'Profil enregistré.', (profile) => this.profile.set(profile));
  }

  savePreferences(draft: NotificationSettings): void {
    this.save(this.api.savePreferences(draft), 'Préférences enregistrées.', (preferences) => {
      this.preferences.set(preferences);
      this.preferencesRegistered.set(true);
    });
  }

  saveAcademy(draft: AcademySettings): void {
    if (!draft.name.trim()) { this.error.set('Le nom de l’académie est requis.'); return; }
    const timezone = draft.timezone.trim();
    try {
      new Intl.DateTimeFormat('fr-FR', { timeZone: timezone });
    } catch {
      this.error.set('Utilisez un fuseau horaire reconnu, par exemple Africa/Casablanca.');
      return;
    }
    this.save(this.api.saveAcademy({ ...draft, timezone }), 'Paramètres de l’académie enregistrés.', (academy) => this.academy.set(academy));
  }

  editSeason(season?: Season): void {
    this.seasonForm.set(season ? { ...season } : { name: '', startsOn: localDate(), endsOn: '', active: true, version: null });
  }

  saveSeason(draft: SeasonDraft): void {
    if (!draft.name.trim() || draft.endsOn <= draft.startsOn) {
      this.error.set('Renseignez le nom et une date de fin après la date de début.');
      return;
    }
    const { id, ...season } = draft;
    this.save(this.api.saveSeason(season, id), 'Saison enregistrée.', (updated) => {
      this.seasons.update((seasons) => [updated, ...seasons.filter((item) => item.id !== updated.id)].sort((a, b) => b.startsOn.localeCompare(a.startsOn)));
      this.seasonForm.set(null);
    });
  }

  private load<T>(request: Observable<T>, pending: { set(value: boolean): void }, onSuccess: (value: T) => void): void {
    request.pipe(finalize(() => pending.set(false)), takeUntilDestroyed(this.destroyRef)).subscribe({
      next: onSuccess,
      error: (error) => this.error.set(requestError(error, 'Impossible de charger les paramètres.')),
    });
  }

  private save<T>(request: Observable<T>, message: string, onSuccess: (value: T) => void): void {
    this.error.set('');
    this.notice.set('');
    this.busy.set(true);
    request.pipe(finalize(() => this.busy.set(false)), takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (result) => { onSuccess(result); this.notice.set(message); },
      error: (error) => this.error.set(requestError(error, 'Impossible d’enregistrer les paramètres.')),
    });
  }
}
