import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { apiErrorMessage } from '../../core/api/api-error';
import { DOSSIER_LABELS, Player, PlayerConsent, PlayerDocument, PlayerInput } from '../../core/models/player.model';
import { AuthService } from '../../core/services/auth.service';
import { PlayerService } from '../../core/services/player.service';
import { TeamService } from '../../core/services/team.service';
import { NoticeComponent } from '../../shared/ui/notice/notice.component';
import { LoadingComponent } from '../../shared/ui/loading/loading.component';
import { StatusPillComponent, PillTone } from '../../shared/ui/status-pill/status-pill.component';
import { IconComponent } from '../../shared/ui/icon/icon.component';
import { PageHeaderComponent } from '../../shared/ui/page-header/page-header.component';
import { PlayerFormComponent } from './player-form.component';

const ENROLLMENT = { PENDING: 'En attente', ACTIVE: 'Active', SUSPENDED: 'Suspendue', CANCELLED: 'Annulée' };
const ENROLLMENT_TONES: Record<keyof typeof ENROLLMENT, PillTone> = { PENDING: 'warning', ACTIVE: 'success', SUSPENDED: 'danger', CANCELLED: 'neutral' };
const DOCUMENTS = { LICENSE: 'Licence', MEDICAL_CERTIFICATE: 'Certificat médical', IDENTITY: 'Pièce d’identité', OTHER: 'Autre' };
const CONSENTS = { ACCOUNT: 'Compte joueur', VIDEO_CAPTURE: 'Captation vidéo', AI_ANALYSIS: 'Analyse par IA', PUBLIC_PROFILE: 'Profil public' };

@Component({
  selector: 'sfa-player-profile',
  standalone: true,
  imports: [DatePipe, RouterLink, FormsModule, PageHeaderComponent, PlayerFormComponent, NoticeComponent, LoadingComponent, StatusPillComponent, IconComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sfa-page-header [title]="name()">
      <a routerLink="/joueurs" class="btn-secondary"><sfa-icon name="chevron-left" [size]="16" /> Liste des joueurs</a>
      @if (canEdit && player() && !draft()) {
        <button type="button" class="btn-primary" (click)="startEdit()">Modifier</button>
      }
    </sfa-page-header>
    <sfa-notice [message]="error()" />
    <sfa-notice tone="success" [message]="notice()" />
    @if (player(); as current) {
      <div class="grid items-start gap-5 lg:grid-cols-2">
        <div class="space-y-5">
        <section class="card">
          <h2 class="section-title">Profil</h2>
          @if (draft(); as edit) {
            <sfa-player-form [draft]="edit" [teams]="teamApi.teams()" [saving]="busy()" (save)="save(edit)" (cancel)="draft.set(null)" />
          } @else {
            <dl class="facts mt-2">
              <div><dt>Naissance</dt><dd>{{ current.birthDate | date:'d MMMM yyyy' }}</dd></div>
              <div><dt>Catégorie</dt><dd>{{ current.category }}</dd></div>
              <div><dt>Maillot</dt><dd>{{ current.jerseyNumber }}</dd></div>
              <div><dt>Poste</dt><dd>{{ current.position }}</dd></div>
              <div><dt>Pied fort</dt><dd>{{ current.foot }}</dd></div>
              <div><dt>Dossier</dt><dd><sfa-status-pill [label]="dossier[current.dossierStatus]" [tone]="current.dossierStatus === 'complet' ? 'success' : 'warning'" /></dd></div>
              <div><dt>Inscription</dt><dd><sfa-status-pill [label]="enrollment[current.enrollmentStatus]" [tone]="enrollmentTones[current.enrollmentStatus]" /></dd></div>
            </dl>
            @if (canApprove && current.enrollmentStatus === 'PENDING' && !current.adminApproved) {
              <button type="button" class="btn-secondary mt-4" [disabled]="busy()" (click)="approve()">Approuver l’inscription</button>
            }
          }
        </section>
        @if (canReadPrivate) {
          <section class="card">
            <h2 class="section-title">Documents</h2>
            <ul class="mt-3 divide-y divide-night-900/10 text-sm">
              @for (file of documents(); track file.id) {
                <li class="flex items-center justify-between gap-3 py-2.5">
                  <div class="min-w-0">
                    <p class="truncate font-semibold">{{ file.fileName }}</p>
                    <p class="text-night-900/70">{{ documentTypes[file.type] }}@if (file.expiresOn) {<span>, expire le {{ file.expiresOn | date:'d MMM yyyy' }}</span> }
                    </p>
                  </div>
                  @if (downloads()[file.id]; as url) {
                    <a [href]="url" target="_blank" rel="noopener" class="btn-link">Ouvrir</a>
                  } @else if (file.scanStatus === 'CLEAN') {
                    <button type="button" class="btn-link" [disabled]="busy()" (click)="download(file.id)">Obtenir le lien</button>
                  }
                </li>
              } @empty { <li class="py-2 text-night-900/70">{{ privateLoading() ? 'Chargement…' : 'Aucun document.' }}</li> }
            </ul>
            <form class="mt-3 border-t pt-4 grid gap-3 sm:grid-cols-2" (ngSubmit)="upload(fileInput)">
              <label class="field">Type
                <select name="type" class="input-field" [(ngModel)]="documentType">
                  @for (type of documentKeys; track type) { <option [value]="type">{{ documentTypes[type] }}</option> }
                </select>
              </label>
              <label class="field">Expiration
                <input name="expiresOn" type="date" class="input-field" [(ngModel)]="expiresOn" />
              </label>
              <label class="field sm:col-span-2">Fichier PDF, JPEG ou PNG
                <input #fileInput type="file" accept="application/pdf,image/jpeg,image/png" class="input-field" required />
              </label>
              <div><button type="submit" class="btn-secondary" [disabled]="busy()">Téléverser le document</button></div>
            </form>
          </section>
        }
        </div>
        <div class="space-y-5">
        @if (canEdit || memberTeams().length) {
          <section class="card">
            <h2 class="section-title">Équipes</h2>
            <ul class="mt-3 divide-y divide-night-900/10 text-sm">
              @for (team of memberTeams(); track team.id) {
                <li class="flex items-center justify-between gap-3 py-2.5">
                  <span>{{ team.name }} · {{ team.season }}</span>
                  @if (team.id === current.teamId) { <sfa-status-pill label="Principale" /> }
                  @else if (canEdit) {
                    <button type="button" class="btn-link" [disabled]="busy()" (click)="removeTeam(team.id)">Retirer</button>
                  }
                </li>
              } @empty { <li class="py-2 text-night-900/70">Aucune équipe attribuée.</li> }
            </ul>
            @if (canEdit && otherTeams().length) {
              <form class="mt-3 border-t pt-4 flex flex-wrap items-end gap-2" (ngSubmit)="addTeam()">
                <label class="field flex-1">Équipe supplémentaire
                  <select name="additionalTeam" [(ngModel)]="additionalTeam" class="input-field" required>
                    <option value="">Choisir une équipe</option>
                    @for (team of otherTeams(); track team.id) {
                      <option [value]="team.id">{{ team.name }} · {{ team.season }}</option>
                    }
                  </select>
                </label>
                <button type="submit" class="btn-secondary" [disabled]="busy() || !additionalTeam">Associer</button>
              </form>
            }
          </section>
        }
        @if (canReadPrivate) {
          <section class="card">
            <h2 class="section-title">Consentements</h2>
            <ul class="mt-3 divide-y divide-night-900/10 text-sm">
              @for (consent of currentConsents(); track consent.id) {
                <li class="flex flex-wrap items-center justify-between gap-2 py-2.5">
                  <span>{{ consentTypes[consent.purpose] }}</span>
                  <span class="flex items-center gap-3"><span class="text-night-900/70">{{ consent.recordedAt | date:'d MMM yyyy' }}</span><sfa-status-pill [label]="consent.granted ? 'Accordé' : 'Refusé'" [tone]="consent.granted ? 'success' : 'neutral'" /></span>
                </li>
              } @empty { <li class="py-2 text-night-900/70">{{ privateLoading() ? 'Chargement…' : 'Aucun consentement enregistré.' }}</li> }
            </ul>
            @if (family) {
              <form class="mt-3 border-t pt-4 grid gap-3 sm:grid-cols-2" #consentForm="ngForm" (ngSubmit)="recordConsent()">
                <label class="field">Consentement
                  <select name="purpose" class="input-field" [(ngModel)]="consentDraft.purpose">
                    @for (purpose of consentKeys; track purpose) { <option [value]="purpose">{{ consentTypes[purpose] }}</option> }
                  </select>
                </label>
                <label class="field">Décision
                  <select name="granted" class="input-field" [(ngModel)]="consentDraft.granted">
                    <option [ngValue]="false">Refuser ou retirer</option>
                    <option [ngValue]="true">Accorder</option>
                  </select>
                </label>
                <label class="field sm:col-span-2">Version du formulaire de consentement
                  <input name="policyVersion" class="input-field" [(ngModel)]="consentDraft.policyVersion" maxlength="40" required />
                </label>
                <div><button type="submit" class="btn-secondary" [disabled]="consentForm.invalid || busy()">Enregistrer</button></div>
              </form>
            }
          </section>
        }
        </div>
      </div>
    } @else if (loading()) {
      <div class="card"><sfa-loading label="Chargement du joueur…" /></div>
    }
  `,
})
export class PlayerProfileComponent {
  private readonly auth = inject(AuthService);
  private readonly api = inject(PlayerService);
  private readonly id = inject(ActivatedRoute).snapshot.paramMap.get('id')!;
  readonly teamApi = inject(TeamService);
  readonly canApprove = this.auth.hasAnyRole('admin');
  readonly canEdit = this.auth.hasAnyRole('admin', 'technical_director');
  readonly family = this.auth.hasAnyRole('parent', 'player');
  readonly canReadPrivate = this.canApprove || this.family;
  readonly player = signal<Player | null>(null);
  readonly name = computed(() => {
    const player = this.player();
    return player ? `${player.firstName} ${player.lastName}` : 'Fiche joueur';
  });
  readonly draft = signal<PlayerInput | null>(null);
  readonly loading = signal(true);
  readonly privateLoading = signal(true);
  readonly busy = signal(false);
  readonly error = signal('');
  readonly notice = signal('');
  readonly documents = signal<PlayerDocument[]>([]);
  readonly consents = signal<PlayerConsent[]>([]);
  readonly downloads = signal<Record<string, string>>({});
  readonly enrollment = ENROLLMENT;
  readonly enrollmentTones = ENROLLMENT_TONES;
  readonly dossier = DOSSIER_LABELS;
  readonly documentTypes = DOCUMENTS;
  readonly consentTypes = CONSENTS;
  readonly documentKeys = Object.keys(DOCUMENTS) as PlayerDocument['type'][];
  readonly consentKeys = Object.keys(CONSENTS) as PlayerConsent['purpose'][];
  readonly currentConsents = computed(() => {
    const latest = new Map<PlayerConsent['purpose'], PlayerConsent>();
    for (const consent of this.consents()) if (!latest.has(consent.purpose)) latest.set(consent.purpose, consent);
    return Array.from(latest.values());
  });
  readonly memberTeams = computed(() => this.teamApi.teams().filter((team) => this.player()?.teamIds.includes(team.id)));
  readonly otherTeams = computed(() => this.teamApi.teams().filter((team) => !this.player()?.teamIds.includes(team.id)));
  additionalTeam = '';
  documentType: PlayerDocument['type'] = 'LICENSE';
  expiresOn = '';
  consentDraft: Pick<PlayerConsent, 'purpose' | 'granted' | 'policyVersion'> = { purpose: 'ACCOUNT', granted: false, policyVersion: '' };

  constructor() {
    void this.load();
  }

  private async load(): Promise<void> {
    if (!/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(this.id)) {
      this.error.set('Cette fiche joueur est introuvable.');
      this.loading.set(false);
      return;
    }
    try {
      this.player.set(await firstValueFrom(this.api.get(this.id)));
      if (this.canReadPrivate) {
        void Promise.all([
          firstValueFrom(this.api.documents(this.id)).then((items) => this.documents.set(items)),
          firstValueFrom(this.api.consents(this.id)).then((items) => this.consents.set(items)),
        ]).catch((error: unknown) => this.error.set(apiErrorMessage(error, 'Impossible de charger les pièces du dossier.')))
          .finally(() => this.privateLoading.set(false));
      }
      await firstValueFrom(this.teamApi.list());
    } catch (error) {
      this.error.set(apiErrorMessage(error, 'Impossible de charger la fiche joueur.'));
    } finally {
      this.loading.set(false);
    }
  }

  startEdit(): void {
    const player = this.player();
    if (!player) return;
    const { firstName, lastName, birthDate, teamId, category, jerseyNumber, position, foot, subject, photoKey, version } = player;
    this.draft.set({ firstName, lastName, birthDate, teamId, category, jerseyNumber, position, foot, subject, photoKey, version });
  }

  async save(input: PlayerInput): Promise<void> {
    await this.run(async () => {
      this.player.set(await firstValueFrom(this.api.update(this.id, input)));
      this.draft.set(null);
    }, 'Impossible d’enregistrer la fiche.', 'Fiche mise à jour.');
  }

  async approve(): Promise<void> {
    await this.run(async () => {
      this.player.set(await firstValueFrom(this.api.approve(this.id)));
    }, 'Impossible d’approuver l’inscription.', 'Approbation enregistrée.');
  }

  async addTeam(): Promise<void> {
    await this.run(async () => {
      await firstValueFrom(this.api.addTeam(this.id, this.additionalTeam));
      this.additionalTeam = '';
      this.player.set(await firstValueFrom(this.api.get(this.id)));
    }, 'Impossible d’associer cette équipe.');
  }

  async removeTeam(teamId: string): Promise<void> {
    await this.run(async () => {
      await firstValueFrom(this.api.removeTeam(this.id, teamId));
      this.player.set(await firstValueFrom(this.api.get(this.id)));
    }, 'Impossible de retirer cette équipe.');
  }

  async upload(input: HTMLInputElement): Promise<void> {
    const file = input.files?.[0];
    if (!file) return;
    const body = new FormData();
    body.set('file', file);
    body.set('type', this.documentType);
    if (this.expiresOn) body.set('expiresOn', this.expiresOn);
    await this.run(async () => {
      const document = await firstValueFrom(this.api.upload(this.id, body));
      this.documents.update((items) => [...items, document]);
      input.value = '';
      this.player.set(await firstValueFrom(this.api.get(this.id)));
    }, 'Impossible de téléverser ce document.', 'Document téléversé.');
  }

  async download(documentId: string): Promise<void> {
    await this.run(async () => {
      const { url, expiresInSeconds } = await firstValueFrom(this.api.download(this.id, documentId));
      this.downloads.update((items) => ({ ...items, [documentId]: url }));
      setTimeout(() => this.downloads.update((items) => {
        if (items[documentId] !== url) return items;
        const updated = { ...items };
        delete updated[documentId];
        return updated;
      }), expiresInSeconds * 1000);
    }, 'Impossible de préparer le téléchargement.');
  }

  async recordConsent(): Promise<void> {
    await this.run(async () => {
      const consent = await firstValueFrom(this.api.recordConsent(this.id, this.consentDraft));
      this.consents.update((items) => [consent, ...items]);
      this.player.set(await firstValueFrom(this.api.get(this.id)));
    }, 'Impossible d’enregistrer le consentement.', 'Consentement enregistré.');
  }

  private async run(action: () => Promise<void>, fallback: string, notice?: string): Promise<void> {
    this.busy.set(true);
    this.error.set('');
    this.notice.set('');
    try {
      await action();
      if (notice) this.notice.set(notice);
    } catch (error) {
      this.error.set(apiErrorMessage(error, fallback));
    } finally {
      this.busy.set(false);
    }
  }
}
