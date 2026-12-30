import { DatePipe } from '@angular/common';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, computed, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Observable, firstValueFrom } from 'rxjs';
import { ApiPage } from '../../core/api/api-page';
import { localDate, requestError } from '../../core/api/feature-api';
import { Player } from '../../core/models/player.model';
import { TrainingSession } from '../../core/models/training.model';
import { AuthService } from '../../core/services/auth.service';
import { PlayerService } from '../../core/services/player.service';
import { TrainingService } from '../../core/services/training.service';
import { NoticeComponent } from '../../shared/ui/notice/notice.component';
import { LoadingComponent } from '../../shared/ui/loading/loading.component';
import { StatusPillComponent, PillTone } from '../../shared/ui/status-pill/status-pill.component';
import { PageHeaderComponent } from '../../shared/ui/page-header/page-header.component';

const AVAILABILITY = { AVAILABLE: 'Disponible', LIMITED: 'Participation limitée', UNAVAILABLE: 'Indisponible' };
const INJURY_STATUS = { ACTIVE: 'En cours', REHABILITATION: 'En rééducation', RESOLVED: 'Clôturée' };
const AVAILABILITY_TONES: Record<keyof typeof AVAILABILITY, PillTone> = { AVAILABLE: 'success', LIMITED: 'warning', UNAVAILABLE: 'danger' };
const INJURY_TONES: Record<keyof typeof INJURY_STATUS, PillTone> = { ACTIVE: 'danger', REHABILITATION: 'warning', RESOLVED: 'success' };
type AvailabilityStatus = keyof typeof AVAILABILITY;
type InjuryStatus = keyof typeof INJURY_STATUS;
type Section = 'injuries' | 'loads' | 'audit';

interface Availability {
  status: AvailabilityStatus;
  version: number;
  updatedAt: string;
}

interface Injury {
  id: string;
  version: number;
  status: InjuryStatus;
  injuredOn: string;
  expectedReturnOn: string | null;
  resolvedOn: string | null;
  diagnosis: string;
  treatment: string | null;
  returnProtocol: string | null;
}

interface TrainingLoad {
  id: string;
  trainedOn: string;
  durationMinutes: number;
  perceivedExertion: number;
  sessionRpeLoad: number;
}

interface AuditEntry {
  id: string;
  occurredAt: string;
  actor: string;
  action: string;
}

const SECTIONS: { key: Section; label: string }[] = [
  { key: 'injuries', label: 'Blessures' },
  { key: 'loads', label: 'Charge d’entraînement' },
  { key: 'audit', label: 'Journal d’accès' },
];

@Component({
  selector: 'sfa-medical',
  standalone: true,
  imports: [DatePipe, FormsModule, PageHeaderComponent, NoticeComponent, LoadingComponent, StatusPillComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './medical.component.html',
})
export class MedicalComponent implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly playerApi = inject(PlayerService);
  private readonly trainingApi = inject(TrainingService);
  private readonly auth = inject(AuthService);
  private playerRequest = 0;
  private sectionRequest = 0;
  private trainingRequest = 0;

  readonly today = localDate();
  readonly availabilityLabels = AVAILABILITY;
  readonly availabilityStatuses = Object.keys(AVAILABILITY) as AvailabilityStatus[];
  readonly availabilityTones = AVAILABILITY_TONES;
  readonly injuryLabels = INJURY_STATUS;
  readonly injuryTones = INJURY_TONES;
  readonly injuryStatuses = Object.keys(INJURY_STATUS) as InjuryStatus[];
  readonly players = signal<Player[]>([]);
  readonly player = signal<Player | null>(null);
  readonly loadingPlayers = signal(false);
  readonly playerError = signal('');
  readonly availability = signal<Availability | null>(null);
  readonly loadingAvailability = signal(false);
  readonly availabilityError = signal('');
  readonly section = signal<Section>('injuries');
  readonly sectionLoading = signal(false);
  readonly sectionError = signal('');
  readonly pageNumber = signal(0);
  readonly lastPage = signal(true);
  readonly injuries = signal<Injury[]>([]);
  readonly loads = signal<TrainingLoad[]>([]);
  readonly audit = signal<AuditEntry[]>([]);
  readonly busy = signal(false);
  readonly mutationError = signal('');
  readonly notice = signal('');
  readonly canWrite = computed(() => this.auth.hasAnyRole('medical'));
  readonly canReadClinical = computed(() => this.canWrite() || (
    this.auth.hasAnyRole('parent', 'player') && this.auth.currentUser()?.playerIds.includes(this.player()?.id ?? '')
  ));
  readonly sections = computed(() => this.canWrite() ? SECTIONS : SECTIONS.filter(({ key }) => key !== 'audit'));
  readonly canRecordLoad = computed(() => {
    const teamId = this.player()?.teamId;
    return this.canWrite() && !!teamId && (
      this.auth.hasAnyRole('technical_director', 'admin') || this.auth.currentUser()?.teamIds.includes(teamId)
    );
  });
  availabilityChoice: AvailabilityStatus | '' = '';
  injuryDraft: Injury | null = null;
  loadDraft: { trainedOn: string; sessionId: string; durationMinutes: number | null; perceivedExertion: number | null } | null = null;
  readonly trainingSessions = signal<TrainingSession[]>([]);
  readonly trainingLoading = signal(false);
  readonly trainingError = signal('');
  readonly deleteId = signal('');

  ngOnInit(): void { void this.loadPlayers(); }

  async loadPlayers(): Promise<void> {
    this.loadingPlayers.set(true);
    this.playerError.set('');
    try {
      const players = await firstValueFrom(this.playerApi.list());
      this.players.set(players);
      if (players.length === 1) this.selectPlayer(players[0].id);
    } catch (error) {
      this.playerError.set(requestError(error, 'Impossible de charger les joueurs.'));
    } finally {
      this.loadingPlayers.set(false);
    }
  }

  selectPlayer(id: string): void {
    const player = this.players().find((item) => item.id === id) ?? null;
    this.playerRequest++;
    this.sectionRequest++;
    this.player.set(player);
    this.availability.set(null);
    this.availabilityError.set('');
    this.availabilityChoice = '';
    this.notice.set('');
    this.mutationError.set('');
    this.resetForms();
    if (player) {
      void this.loadAvailability(player);
      if (this.canReadClinical()) this.openSection('injuries');
    }
  }

  private async loadAvailability(player: Player): Promise<void> {
    const request = this.playerRequest;
    this.loadingAvailability.set(true);
    try {
      const availability = await firstValueFrom(this.http.get<Availability>(this.url(player, 'availability')));
      if (request === this.playerRequest) this.setAvailability(availability);
    } catch (error) {
      if (request === this.playerRequest && !(error instanceof HttpErrorResponse && error.status === 404))
        this.availabilityError.set(requestError(error, 'Impossible de charger la disponibilité.'));
    } finally {
      if (request === this.playerRequest) this.loadingAvailability.set(false);
    }
  }

  private setAvailability(value: Availability): void {
    this.availability.set(value);
    this.availabilityChoice = value.status;
  }

  openSection(section: Section): void {
    this.section.set(section);
    this.resetForms();
    this.notice.set('');
    this.mutationError.set('');
    void this.loadPage(0);
  }

  async loadPage(page: number): Promise<void> {
    const player = this.player();
    if (!player) return;
    const section = this.section();
    const request = ++this.sectionRequest;
    this.sectionLoading.set(true);
    this.sectionError.set('');
    const params = { page, size: 20 };
    const url = this.url(player, section);
    try {
      let result: ApiPage<Injury | TrainingLoad | AuditEntry>;
      switch (section) {
        case 'injuries': {
          const entries = await firstValueFrom(this.http.get<ApiPage<Injury>>(url, { params }));
          if (request === this.sectionRequest) this.injuries.set(entries.content);
          result = entries;
          break;
        }
        case 'loads': {
          const entries = await firstValueFrom(this.http.get<ApiPage<TrainingLoad>>(url, { params }));
          if (request === this.sectionRequest) this.loads.set(entries.content);
          result = entries;
          break;
        }
        case 'audit': {
          const entries = await firstValueFrom(this.http.get<ApiPage<AuditEntry>>(url, { params }));
          if (request === this.sectionRequest) this.audit.set(entries.content);
          result = entries;
          break;
        }
      }
      if (request !== this.sectionRequest) return;
      if (!result.content.length && page > 0) { await this.loadPage(page - 1); return; }
      this.pageNumber.set(result.number);
      this.lastPage.set(result.last);
    } catch (error) {
      if (request === this.sectionRequest) this.sectionError.set(requestError(error, 'Impossible de charger ces informations.'));
    } finally {
      if (request === this.sectionRequest) this.sectionLoading.set(false);
    }
  }

  saveAvailability(player: Player): void {
    if (!player.teamId || !this.availabilityChoice) return;
    const action = this.http.put<Availability>(this.url(player, 'availability'), {
      teamId: player.teamId, status: this.availabilityChoice, version: this.availability()?.version,
    });
    void this.mutate(action, 'Disponibilité enregistrée.', (result) => this.setAvailability(result));
  }

  editInjury(injury?: Injury): void {
    this.deleteId.set('');
    this.mutationError.set('');
    this.notice.set('');
    this.injuryDraft = injury ? { ...injury } : {
      id: '', version: 0, status: 'ACTIVE', injuredOn: this.today, expectedReturnOn: null,
      resolvedOn: null, diagnosis: '', treatment: null, returnProtocol: null,
    };
  }

  saveInjury(player: Player): void {
    const draft = this.injuryDraft;
    if (!player.teamId || !draft?.diagnosis.trim()) return;
    const { id, version, ...fields } = draft;
    const input = {
      ...fields, teamId: player.teamId, version: id ? version : undefined,
      expectedReturnOn: draft.expectedReturnOn || null, resolvedOn: draft.status === 'RESOLVED' ? draft.resolvedOn || null : null,
    };
    const url = this.url(player, 'injuries');
    const action = id ? this.http.put<Injury>(`${url}/${id}`, input) : this.http.post<Injury>(url, input);
    void this.mutate(action, 'Blessure enregistrée.', () => {
      this.injuryDraft = null;
      void this.loadPage(id ? this.pageNumber() : 0);
    });
  }

  deleteInjury(player: Player, id: string): void {
    const action = this.http.delete<void>(`${this.url(player, 'injuries')}/${id}`);
    void this.mutate(action, 'Blessure supprimée.', () => {
      this.deleteId.set('');
      void this.loadPage(this.pageNumber());
    });
  }

  startLoad(player: Player): void {
    this.mutationError.set('');
    this.notice.set('');
    this.loadDraft = { trainedOn: this.today, sessionId: '', durationMinutes: null, perceivedExertion: null };
    void this.selectLoadDate(player, this.today);
  }

  async selectLoadDate(player: Player, date: string): Promise<void> {
    if (!this.loadDraft || !player.teamId) return;
    const request = ++this.trainingRequest;
    this.loadDraft.trainedOn = date;
    this.loadDraft.sessionId = '';
    this.trainingSessions.set([]);
    this.trainingError.set('');
    this.trainingLoading.set(!!date);
    if (!date) return;
    const start = new Date(`${date}T00:00:00`);
    const end = new Date(start);
    end.setDate(end.getDate() + 1);
    try {
      const sessions = await firstValueFrom(this.trainingApi.list(player.teamId, start.toISOString(), end.toISOString()));
      if (request === this.trainingRequest)
        this.trainingSessions.set(sessions.filter((session) => session.status === 'COMPLETED'));
    } catch (error) {
      if (request === this.trainingRequest) this.trainingError.set(requestError(error, 'Impossible de charger les séances.'));
    } finally {
      if (request === this.trainingRequest) this.trainingLoading.set(false);
    }
  }

  saveLoad(player: Player): void {
    if (!this.loadDraft) return;
    void this.mutate(this.http.post<TrainingLoad>(this.url(player, 'loads'), this.loadDraft), 'Charge enregistrée.', () => {
      this.resetForms();
      void this.loadPage(0);
    });
  }

  resetForms(): void {
    this.injuryDraft = null;
    this.loadDraft = null;
    this.trainingRequest++;
    this.trainingLoading.set(false);
    this.deleteId.set('');
  }

  private async mutate<T>(action: Observable<T>, message: string, onSuccess: (result: T) => void): Promise<void> {
    this.busy.set(true);
    this.mutationError.set('');
    this.notice.set('');
    try {
      onSuccess(await firstValueFrom(action));
      this.notice.set(message);
    } catch (error) {
      this.mutationError.set(requestError(error, 'Impossible d’enregistrer cette modification.'));
    } finally {
      this.busy.set(false);
    }
  }

  private url(player: Player, resource: string): string { return `/api/v1/medical/players/${player.id}/${resource}`; }
}
