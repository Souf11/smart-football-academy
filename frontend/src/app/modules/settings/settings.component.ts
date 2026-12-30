import { AfterViewInit, ChangeDetectionStrategy, Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Observable, finalize } from 'rxjs';
import { localDate, requestError, shortDate } from '../../core/api/feature-api';
import { AcademySettings, NotificationSettings, ProfileSettings, Season, SecuritySettings } from '../../core/models/settings.model';
import { AuthService } from '../../core/services/auth.service';
import { SettingsService } from '../../core/services/settings.service';
import { NoticeComponent } from '../../shared/ui/notice/notice.component';
import { LoadingComponent } from '../../shared/ui/loading/loading.component';
import { StatusPillComponent } from '../../shared/ui/status-pill/status-pill.component';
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
  imports: [FormsModule, PageHeaderComponent, RouterLink, NoticeComponent, LoadingComponent, StatusPillComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sfa-page-header title="Paramètres">
      @if (isAdmin) { <a class="btn-secondary" routerLink="/invitations">Gérer les invitations</a> }
    </sfa-page-header>
    <sfa-notice [message]="error()" />
    <sfa-notice tone="success" [message]="notice()" />

    <div class="grid items-start gap-6 lg:grid-cols-[13rem_minmax(0,1fr)]">
    <nav aria-label="Sections des paramètres" class="-mx-1 flex gap-1 overflow-x-auto px-1 py-1 lg:sticky lg:top-7 lg:flex-col">
      @for (section of sections; track section.id) {
        <a routerLink="." [fragment]="section.id" (click)="jump(section.id)" class="shrink-0 rounded-lg px-3 py-2 text-sm font-medium text-night-900/80 transition-colors hover:bg-white hover:text-night-900">{{ section.label }}</a>
      }
    </nav>
    <div class="min-w-0 max-w-3xl space-y-5">
      <section class="card scroll-mt-6" id="sec-profil">
        <h2 class="mb-4 section-title">Profil</h2>
        @if (profile(); as draft) {
          <form #profileForm="ngForm" class="grid gap-4 sm:grid-cols-2" (ngSubmit)="saveProfile(draft)">
            <label class="field">Prénom
              <input class="input-field" name="firstName" [(ngModel)]="draft.firstName" maxlength="100" required />
            </label>
            <label class="field">Nom
              <input class="input-field" name="lastName" [(ngModel)]="draft.lastName" maxlength="100" required />
            </label>
            <label class="field">Adresse e-mail<input class="input-field" [value]="draft.email ?? ''" type="email" readonly /></label>
            <label class="field">Téléphone<input class="input-field" [value]="draft.phone ?? ''" type="tel" readonly /></label>
            <label class="field">Langue préférée
              <select class="input-field" name="language" [(ngModel)]="draft.language">
                @for (language of languages; track language.value) { <option [value]="language.value">{{ language.label }}</option> }
              </select>
            </label>
            <button class="btn-primary justify-self-start sm:col-span-2" type="submit" [disabled]="profileForm.invalid || busy()">Enregistrer le profil</button>
          </form>
        } @else if (profileLoading()) { <sfa-loading label="Chargement du profil…" [rows]="2" /> }
        @else { <p class="muted">Le profil est indisponible.</p> }
      </section>

      <section class="card scroll-mt-6" id="sec-securite">
        <h2 class="mb-4 section-title">Sécurité</h2>
        @if (security(); as account) {
          <p class="mb-3 text-sm text-night-900/70">
            Gérez votre mot de passe, vos coordonnées, vos méthodes de vérification et vos sessions dans votre compte.
          </p>
          @if (account.staffMfaRequired) { <p class="mb-3 text-sm">La vérification en deux étapes est obligatoire pour votre compte.</p> }
          <a class="btn-secondary inline-flex" [href]="account.accountManagementUrl" target="_blank" rel="noopener noreferrer">Gérer mon compte</a>
        } @else if (securityLoading()) { <sfa-loading label="Chargement…" [rows]="2" /> }
        @else { <p class="muted">La gestion du compte est indisponible.</p> }
      </section>

      <section class="card scroll-mt-6" id="sec-notifications">
        <h2 class="mb-4 section-title">Notifications</h2>
        @if (preferences(); as draft) {
          @if (!preferencesRegistered()) {
            <p class="mb-3 text-sm text-night-900/70">Enregistrez vos préférences pour recevoir des messages et apparaître dans l’annuaire selon votre rôle.</p>
          }
          <form class="space-y-3" (ngSubmit)="savePreferences(draft)">
            <div class="grid gap-2 sm:grid-cols-2">
              @for (channel of notifications; track channel.key) {
                <label class="check py-1.5"><input type="checkbox" [name]="channel.key" [(ngModel)]="draft[channel.key]" /> {{ channel.label }}</label>
              }
            </div>
            <button class="btn-primary" type="submit" [disabled]="busy()">Enregistrer les notifications</button>
          </form>
        } @else if (preferencesLoading()) { <sfa-loading label="Chargement…" [rows]="2" /> }
        @else { <p class="muted">Les préférences sont indisponibles.</p> }
      </section>

      @if (canManageAcademy) {
        <section class="card scroll-mt-6" id="sec-academie">
          <h2 class="mb-4 section-title">Académie et saisons</h2>
          @if (academy(); as draft) {
            <form #academyForm="ngForm" class="grid gap-4 sm:grid-cols-2" (ngSubmit)="saveAcademy(draft)">
              <label class="field">Nom de l’académie
                <input class="input-field" name="academy" [(ngModel)]="draft.name" maxlength="120" required [readonly]="!isAdmin" />
              </label>
              <label class="field">Fuseau horaire
                <input class="input-field" name="timezone" [(ngModel)]="draft.timezone" placeholder="Africa/Casablanca" maxlength="50" required [readonly]="!isAdmin" />
              </label>
              <label class="field">Langue
                <select class="input-field" name="academyLanguage" [(ngModel)]="draft.language" [disabled]="!isAdmin">
                  @for (language of languages; track language.value) { <option [value]="language.value">{{ language.label }}</option> }
                </select>
              </label>
              <label class="field">Conservation des vidéos (jours)
                <input class="input-field" name="retention" type="number" min="1" max="3650" step="1" [(ngModel)]="draft.rawVideoRetentionDays" required [readonly]="!isAdmin" />
              </label>
              <label class="field">Saison courante
                <select class="input-field" name="currentSeason" [(ngModel)]="draft.currentSeasonId" [disabled]="!isAdmin">
                  <option [ngValue]="null">Aucune</option>
                  @for (season of seasons(); track season.id) { <option [ngValue]="season.id">{{ season.name }}</option> }
                </select>
              </label>
              @if (isAdmin) {
                <button class="btn-primary justify-self-start sm:col-span-2" type="submit" [disabled]="academyForm.invalid || busy()">Enregistrer l’académie</button>
              }
            </form>
          } @else if (academyLoading()) { <sfa-loading label="Chargement…" [rows]="2" /> }
        @else { <p class="muted">Les paramètres de l’académie sont indisponibles.</p> }

          <div class="mt-6 flex items-center justify-between gap-2 border-t pt-4">
            <h3 class="section-title !text-lg">Saisons</h3>
            @if (isAdmin) { <button class="btn-secondary btn-sm" type="button" [disabled]="busy()" (click)="editSeason()">Créer une saison</button> }
          </div>
          @if (seasonForm(); as draft) {
            <form class="my-3 grid gap-3 sm:grid-cols-2" #editor="ngForm" (ngSubmit)="saveSeason(draft)">
              <label class="field">Nom<input class="input-field" name="seasonName" [(ngModel)]="draft.name" maxlength="40" required /></label>
              <label class="check self-end py-2.5"><input name="activeSeason" type="checkbox" [(ngModel)]="draft.active" /> Saison active</label>
              <label class="field">Début<input class="input-field" name="startsOn" type="date" [(ngModel)]="draft.startsOn" required /></label>
              <label class="field">Fin<input class="input-field" name="endsOn" type="date" [(ngModel)]="draft.endsOn" required /></label>
              <div class="flex gap-2">
                <button class="btn-primary" type="submit" [disabled]="editor.invalid || busy()">Enregistrer</button>
                <button class="btn-secondary" type="button" [disabled]="busy()" (click)="seasonForm.set(null)">Fermer</button>
              </div>
            </form>
          }
          <ul class="mt-2 divide-y text-sm">
            @for (season of seasons(); track season.id) {
              <li class="flex flex-wrap items-center justify-between gap-3 py-2">
                <span class="flex flex-wrap items-center gap-x-3 gap-y-1"><strong class="font-semibold">{{ season.name }}</strong><span class="text-night-900/70">{{ dateLabel(season.startsOn) }} – {{ dateLabel(season.endsOn) }}</span>@if (season.active) { <sfa-status-pill label="Active" tone="success" /> }</span>
                @if (isAdmin) { <button class="btn-link" type="button" (click)="editSeason(season)" [disabled]="busy()">Modifier</button> }
              </li>
            } @empty { <li class="py-2 text-night-900/70">{{ seasonsLoading() ? 'Chargement des saisons…' : 'Aucune saison configurée.' }}</li> }
          </ul>
        </section>
      }
    </div>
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

  readonly sections = [
    { id: 'sec-profil', label: 'Profil' }, { id: 'sec-securite', label: 'Sécurité' }, { id: 'sec-notifications', label: 'Notifications' },
    ...(this.canManageAcademy ? [{ id: 'sec-academie', label: 'Académie et saisons' }] : []),
  ];

  jump(id: string): void {
    const smooth = !window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    document.getElementById(id)?.scrollIntoView({ behavior: smooth ? 'smooth' : 'auto' });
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
