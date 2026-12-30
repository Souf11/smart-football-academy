import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Observable, catchError, finalize, forkJoin, map, of, switchMap } from 'rxjs';
import { localDateTime, requestError } from '../../core/api/feature-api';
import { ConvocationEntry, ConvocationStatus, LineupSlot, MatchFixture } from '../../core/models/match.model';
import { Player } from '../../core/models/player.model';
import { AuthService } from '../../core/services/auth.service';
import { MatchService } from '../../core/services/match.service';
import { PlayerService } from '../../core/services/player.service';
import { TeamService } from '../../core/services/team.service';
import { NoticeComponent } from '../../shared/ui/notice/notice.component';
import { LoadingComponent } from '../../shared/ui/loading/loading.component';
import { StatusPillComponent, PillTone } from '../../shared/ui/status-pill/status-pill.component';
import { IconComponent } from '../../shared/ui/icon/icon.component';
import { PageHeaderComponent } from '../../shared/ui/page-header/page-header.component';

const CONVOCATIONS: Record<ConvocationStatus, string> = {
  CONFIRMED: 'Confirmé', PENDING: 'En attente', UNAVAILABLE: 'Indisponible',
};

const CONVOCATION_TONES: Record<ConvocationStatus, PillTone> = { CONFIRMED: 'success', PENDING: 'warning', UNAVAILABLE: 'danger' };

const STATUS = { SCHEDULED: 'Planifié', COMPLETED: 'Terminé', CANCELLED: 'Annulé' };
const STATUS_TONES: Record<keyof typeof STATUS, PillTone> = { SCHEDULED: 'info', COMPLETED: 'success', CANCELLED: 'neutral' };

@Component({
  selector: 'sfa-matches',
  standalone: true,
  imports: [DatePipe, FormsModule, PageHeaderComponent, RouterLink, NoticeComponent, LoadingComponent, StatusPillComponent, IconComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sfa-page-header title="Matchs">
      @if (canEdit()) {
        <button type="button" class="btn-primary" [disabled]="!teamId() || busy()" (click)="openNew()">
          <sfa-icon name="plus" [size]="16" /> Nouveau match
        </button>
      }
    </sfa-page-header>

    <div class="toolbar justify-between">
      <label class="field">Équipe
        <select class="input-field min-w-48" [ngModel]="teamId()" (ngModelChange)="chooseTeam($event)">
          <option value="" disabled>Choisir une équipe</option>
          @for (team of teams.teams(); track team.id) {
            <option [value]="team.id">{{ team.name }}</option>
          }
        </select>
      </label>
      <div class="flex items-center gap-1">
        <button type="button" class="btn-secondary btn-icon" aria-label="Année précédente" (click)="year.update(previousYear)"><sfa-icon name="chevron-left" [size]="18" /></button>
        <span class="min-w-16 text-center text-sm font-semibold tabular-nums">{{ year() }}</span>
        <button type="button" class="btn-secondary btn-icon" aria-label="Année suivante" (click)="year.update(nextYear)"><sfa-icon name="chevron-right" [size]="18" /></button>
      </div>
    </div>

    <sfa-notice [message]="error()" />
    @if (createOpen()) {
      <form class="card mb-4 grid gap-3 sm:grid-cols-2" #createForm="ngForm" (ngSubmit)="createFixture()">
        <label class="field">Compétition<input class="input-field" name="competition" [(ngModel)]="draft.competition" maxlength="160" required /></label>
        <label class="field">Lieu<input class="input-field" name="venue" [(ngModel)]="draft.venue" maxlength="200" required /></label>
        <label class="field">Équipe à domicile<input class="input-field" name="homeTeam" [(ngModel)]="draft.homeTeam" maxlength="160" required /></label>
        <label class="field">Équipe à l’extérieur<input class="input-field" name="awayTeam" [(ngModel)]="draft.awayTeam" maxlength="160" required /></label>
        <label class="field">Début<input class="input-field" type="datetime-local" name="startsAt" [(ngModel)]="draft.startsAt" required /></label>
        <label class="field">Fin<input class="input-field" type="datetime-local" name="endsAt" [(ngModel)]="draft.endsAt" required /></label>
        <label class="check sm:col-span-2"><input type="checkbox" name="home" [(ngModel)]="draft.home" /> L’académie joue à domicile</label>
        <div class="flex flex-wrap gap-2">
          <button type="submit" class="btn-primary" [disabled]="busy() || loading() || createForm.invalid">{{ editing() ? 'Enregistrer le match' : 'Créer le match' }}</button>
          <button type="button" class="btn-secondary" [disabled]="busy()" (click)="createOpen.set(false)">Fermer</button>
        </div>
      </form>
    }

    <div class="grid items-start gap-5" [class]="selected() ? 'lg:grid-cols-[20rem_minmax(0,1fr)]' : ''">
    <section class="panel">
      <div class="panel-head"><h2 class="section-title">Calendrier et résultats</h2></div>
      @if (loading() || teamsLoading()) { <div class="p-5"><sfa-loading label="Chargement des matchs…" /></div> }
      @else {
        <ul class="max-h-80 divide-y overflow-y-auto lg:max-h-[70vh]">
          @for (fixture of fixtures(); track fixture.id) {
            <li>
              <button type="button" class="block w-full px-5 py-3 text-left text-sm transition-colors focus-visible:outline-offset-[-2px]" (click)="select(fixture.id)"
                      [class]="selectedId() === fixture.id ? 'bg-pitch-50' : 'hover:bg-mist'" [attr.aria-pressed]="selectedId() === fixture.id">
                <span class="mb-1 flex items-center justify-between gap-2 text-xs text-night-900/70">
                  <span class="tabular-nums">{{ fixture.startsAt | date:'EEE d MMM, HH:mm' }}</span>
                  @if (fixture.status === 'CANCELLED') { <sfa-status-pill [label]="status[fixture.status]" /> }
                </span>
                <span class="flex justify-between gap-3 font-semibold"><span>{{ fixture.homeTeam }}</span><span class="tabular-nums">{{ fixture.scoreHome }}</span></span>
                <span class="flex justify-between gap-3 font-semibold"><span>{{ fixture.awayTeam }}</span><span class="tabular-nums">{{ fixture.scoreAway }}</span></span>
              </button>
            </li>
          } @empty { <li class="empty">{{ teamId() ? 'Aucun match cette année.' : 'Aucune équipe disponible.' }}</li> }
        </ul>
      }
    </section>

    @if (selected(); as fixture) {
      <section class="card min-w-0">
        <div class="flex flex-wrap items-start justify-between gap-3">
          <div>
            <div class="flex flex-wrap items-center gap-x-3 gap-y-1">
              <h2 class="section-title !text-2xl">{{ fixture.homeTeam }} {{ fixture.scoreHome !== null && fixture.scoreAway !== null ? fixture.scoreHome + ' – ' + fixture.scoreAway : '–' }} {{ fixture.awayTeam }}</h2>
              <sfa-status-pill [label]="status[fixture.status]" [tone]="statusTones[fixture.status]" />
            </div>
            <p class="muted mt-1">{{ fixture.startsAt | date:'EEEE d MMMM, HH:mm' }}, {{ fixture.venue }}</p>
            <p class="muted">{{ fixture.competition }}</p>
          </div>
          <div class="flex flex-wrap gap-2">
            @if (canEdit() && fixture.status === 'SCHEDULED') {
              <button type="button" class="btn-secondary btn-sm" [disabled]="busy()" (click)="openEdit(fixture)">Modifier le match</button>
            }
            @if (auth.hasAnyRole('admin', 'technical_director', 'coach', 'medical', 'analyst', 'parent', 'player')) {
              <a class="btn-secondary btn-sm" routerLink="/analyse-video"
                 [queryParams]="{ teamId: fixture.teamId, matchId: fixture.id, matchLabel: fixture.homeTeam + ' – ' + fixture.awayTeam }"><sfa-icon name="video" [size]="16" /> Analyse vidéo</a>
            }
          </div>
        </div>

        @if (detailsLoading()) { <div class="mt-5"><sfa-loading label="Chargement de la composition…" /></div> }
        @else {
          <div class="mt-5 grid gap-6 border-t pt-5 xl:grid-cols-2">
            @if (canEdit() || convocation().length) {
              <div>
                <h3 class="section-title !text-lg">Convocation</h3>
                <p class="muted mb-2">{{ fixture.convocationPublished ? 'Publiée' : 'En préparation' }}, {{ convocation().length }} {{ convocation().length > 1 ? 'joueurs' : 'joueur' }}</p>
                @if (canEdit() && fixture.status === 'SCHEDULED' && !fixture.convocationPublished) {
                  <ul class="max-h-72 divide-y overflow-auto rounded-lg border px-3">
                    @for (player of roster(); track player.id) {
                      <li class="py-2 text-sm"><label class="check">
                        <input type="checkbox" [checked]="draftRoster().has(player.id)" (change)="togglePlayer(player.id)" [disabled]="busy()" />
                        {{ player.firstName }} {{ player.lastName }}
                      </label></li>
                    } @empty { <li class="py-2 text-sm">Aucun joueur dans l’équipe.</li> }
                  </ul>
                  <div class="mt-3 flex flex-wrap gap-2">
                    <button type="button" class="btn-secondary" [disabled]="busy() || !draftRoster().size" (click)="saveRoster(fixture.id)">Enregistrer les joueurs</button>
                    <button type="button" class="btn-primary" [disabled]="busy() || !convocation().length || rosterChanged()" (click)="publish(fixture.id)">Publier</button>
                  </div>
                } @else {
                  <ul class="divide-y text-sm">
                    @for (entry of convocation(); track entry.playerId) {
                      <li class="flex flex-wrap items-center justify-between gap-2 py-2">
                        <span class="flex flex-1 flex-wrap items-center justify-between gap-2"><span class="font-medium">{{ playerName(entry.playerId) }}</span><sfa-status-pill [label]="convocationLabels[entry.status]" [tone]="convocationTones[entry.status]" /></span>
                        @if (!canEdit() && fixture.status === 'SCHEDULED' && fixture.convocationPublished) {
                          <span class="flex gap-2">
                            <button type="button" class="btn-secondary btn-sm" [disabled]="busy() || entry.status === 'CONFIRMED'" (click)="respond(fixture.id, entry.playerId, 'CONFIRMED')">Confirmer</button>
                            <button type="button" class="btn-secondary btn-sm" [disabled]="busy() || entry.status === 'UNAVAILABLE'" (click)="respond(fixture.id, entry.playerId, 'UNAVAILABLE')">Indisponible</button>
                          </span>
                        }
                      </li>
                    }
                  </ul>
                }
              </div>
            }
            <div>
              <h3 class="section-title !text-lg">Composition {{ fixture.formation ?? '' }}</h3>
              @if (lineup().length) {
                <div class="relative my-2 aspect-[16/10] overflow-hidden rounded-lg border-8 border-pitch-700 bg-pitch-700" aria-hidden="true">
                  <div class="absolute inset-1 border border-white/40"></div>
                  <div class="absolute inset-y-1 left-1/2 border-l border-white/40"></div>
                  <div class="absolute left-1/2 top-1/2 h-14 w-14 -translate-x-1/2 -translate-y-1/2 rounded-full border border-white/40"></div>
                  @for (slot of lineup(); track slot.playerId) {
                    <span class="absolute flex h-6 w-6 -translate-x-1/2 -translate-y-1/2 items-center justify-center rounded-full bg-white text-xs font-bold"
                          [style.left.%]="slot.x" [style.top.%]="slot.y">{{ slot.jerseyNumber }}</span>
                  }
                </div>
              }
              <ul class="my-2 divide-y text-sm">
                @for (slot of lineup(); track slot.playerId) {
                  <li class="flex items-center gap-3 py-2"><span class="w-6 text-right font-semibold tabular-nums">{{ slot.jerseyNumber }}</span><span class="font-medium">{{ playerName(slot.playerId) }}</span><span class="ml-auto text-night-900/70">{{ slot.goalkeeper ? 'Gardien' : '' }}{{ slot.goalkeeper && slot.captain ? ', ' : '' }}{{ slot.captain ? 'Capitaine' : '' }}</span></li>
                } @empty { <li class="py-2 text-night-900/70">Aucune composition enregistrée.</li> }
              </ul>
              @if (canEdit() && fixture.status === 'SCHEDULED' && fixture.convocationPublished) {
                <form class="mb-2 flex flex-wrap items-end gap-2" #formationForm="ngForm" (ngSubmit)="saveFormation(fixture.id)">
                  <label class="field">Formation
                    <input class="input-field w-32" name="formation" placeholder="4-3-3" pattern="[1-5](-[1-5]){1,4}" [(ngModel)]="draftFormation" required />
                  </label>
                  <button type="submit" class="btn-secondary" [disabled]="formationForm.invalid || busy()">Enregistrer la formation</button>
                </form>
                <button class="btn-secondary" type="button" (click)="editLineup()">{{ editingLineup() ? 'Fermer' : 'Modifier la composition' }}</button>
                @if (editingLineup()) {
                  <form class="mt-3 space-y-3" #lineupForm="ngForm" (ngSubmit)="saveLineup(fixture.id)">
                    @for (slot of draftLineup; track $index; let index = $index) {
                      <fieldset class="grid grid-cols-4 gap-x-3 gap-y-2.5 border-t pt-4 text-sm">
                        <legend class="sr-only">Joueur {{ index + 1 }}</legend>
                        <label class="field col-span-3">Joueur {{ index + 1 }}
                          <select class="input-field" [name]="'player' + index" [(ngModel)]="slot.playerId" required>
                            <option value="">Choisir un joueur</option>
                            @for (entry of lineupCandidates(); track entry.playerId) {
                              <option [value]="entry.playerId">{{ playerName(entry.playerId) }}</option>
                            }
                          </select>
                        </label>
                        <label class="field">N° <input class="input-field" type="number" min="1" max="99" [name]="'jersey' + index" [(ngModel)]="slot.jerseyNumber" required /></label>
                        <label class="field col-span-2">Position X (%) <input class="input-field" type="number" min="0" max="100" step="any" [name]="'x' + index" [(ngModel)]="slot.x" required /></label>
                        <label class="field col-span-2">Position Y (%) <input class="input-field" type="number" min="0" max="100" step="any" [name]="'y' + index" [(ngModel)]="slot.y" required /></label>
                        <div class="col-span-4 flex flex-wrap items-center gap-x-5 gap-y-2">
                          <label class="check"><input type="checkbox" [name]="'keeper' + index" [(ngModel)]="slot.goalkeeper" /> Gardien</label>
                          <label class="check"><input type="checkbox" [name]="'captain' + index" [(ngModel)]="slot.captain" /> Capitaine</label>
                          <button type="button" class="btn-link-danger ml-auto" [attr.aria-label]="'Retirer le joueur ' + (index + 1)" (click)="removeSlot(index)">Retirer</button>
                        </div>
                      </fieldset>
                    }
                    <div class="flex flex-wrap gap-2">
                      <button type="button" class="btn-secondary" [disabled]="draftLineup.length >= 11" (click)="addSlot()">Ajouter un joueur</button>
                      <button type="submit" class="btn-primary" [disabled]="lineupForm.invalid || busy()">Enregistrer</button>
                    </div>
                  </form>
                }
              }
            </div>
          </div>
        }

        @if (canEdit() && fixture.status === 'SCHEDULED') {
          <form class="mt-5 flex flex-wrap items-end gap-3 border-t pt-4" #scoreForm="ngForm" (ngSubmit)="saveResult(fixture.id)">
            <label class="field">Score domicile<input class="input-field w-24" type="number" min="0" max="99" name="homeScore" [(ngModel)]="scoreHome" required /></label>
            <label class="field">Score extérieur<input class="input-field w-24" type="number" min="0" max="99" name="awayScore" [(ngModel)]="scoreAway" required /></label>
            <button class="btn-primary" type="submit" [disabled]="scoreForm.invalid || busy()">Enregistrer le résultat</button>
            <button class="btn-danger ml-auto" type="button" [disabled]="busy()" (click)="cancel(fixture.id)">Annuler le match</button>
          </form>
        }
      </section>
    }
    </div>
  `,
})
export class MatchesComponent {
  private readonly api = inject(MatchService);
  readonly auth = inject(AuthService);
  private readonly route = inject(ActivatedRoute);
  private readonly players = inject(PlayerService);
  private readonly destroyRef = inject(DestroyRef);
  readonly teams = inject(TeamService);
  readonly error = signal('');
  readonly teamsLoading = signal(true);
  readonly loading = signal(false);
  readonly detailsLoading = signal(false);
  readonly busy = signal(false);
  readonly teamId = signal('');
  readonly year = signal(new Date().getFullYear());
  readonly previousYear = (year: number) => year - 1;
  readonly nextYear = (year: number) => year + 1;
  readonly selectedId = signal('');
  readonly createOpen = signal(false);
  readonly editing = signal<MatchFixture | null>(null);
  readonly editingLineup = signal(false);
  readonly fixtures = signal<MatchFixture[]>([]);
  readonly selected = computed(() => this.fixtures().find((match) => match.id === this.selectedId()));
  readonly roster = signal<Player[]>([]);
  readonly convocation = signal<ConvocationEntry[]>([]);
  readonly lineup = signal<LineupSlot[]>([]);
  readonly draftRoster = signal(new Set<string>());
  readonly rosterChanged = computed(() => this.draftRoster().size !== this.convocation().length ||
    this.convocation().some((entry) => !this.draftRoster().has(entry.playerId)));
  readonly lineupCandidates = computed(() => this.convocation().filter((entry) => entry.status !== 'UNAVAILABLE'));
  readonly canEdit = computed(() => this.auth.currentUser()?.roles.some((r) => r === 'coach' || r === 'technical_director') ?? false);
  readonly convocationLabels = CONVOCATIONS;
  readonly convocationTones = CONVOCATION_TONES;
  readonly status = STATUS;
  readonly statusTones = STATUS_TONES;

  private readonly range = computed(() => ({ teamId: this.teamId(), year: this.year() }));
  draft = this.emptyDraft();
  draftLineup: LineupSlot[] = [];
  draftFormation = '';
  scoreHome: number | null = null;
  scoreAway: number | null = null;

  constructor() {
    const focus = this.route.snapshot.queryParamMap;
    const initialYear = Number(focus.get('year'));
    if (Number.isInteger(initialYear) && initialYear >= 1900 && initialYear <= 9998) this.year.set(initialYear);
    let focusId = focus.get('matchId');
    this.teams.list().pipe(finalize(() => this.teamsLoading.set(false)), takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (teams) => this.teamId.set(teams.find((team) => team.id === focus.get('teamId'))?.id ?? teams[0]?.id ?? ''),
      error: (error) => this.error.set(requestError(error, 'Impossible de charger les équipes.')),
    });

    toObservable(this.range).pipe(
      switchMap(({ teamId, year }) => {
        this.fixtures.set([]);
        this.selectedId.set('');
        if (!teamId) return of([]);
        this.loading.set(true);
        return this.api.list(teamId, new Date(year, 0, 1).toISOString(), new Date(year + 1, 0, 1).toISOString()).pipe(
          catchError((error) => { this.error.set(requestError(error, 'Impossible de charger les matchs.')); return of([]); }),
          finalize(() => this.loading.set(false)),
        );
      }),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((fixtures) => {
      this.fixtures.set(fixtures);
      const firstUpcoming = fixtures.find((match) => match.status === 'SCHEDULED' && Date.parse(match.startsAt) >= Date.now());
      if (fixtures.length) {
        this.select(fixtures.find((fixture) => fixture.id === focusId)?.id ?? firstUpcoming?.id ?? fixtures.at(-1)?.id ?? '');
        focusId = null;
      }
    });

    toObservable(this.selectedId).pipe(
      switchMap((id) => {
        this.roster.set([]);
        this.lineup.set([]);
        this.setConvocation([]);
        if (!id) return of(null);
        this.detailsLoading.set(true);
        const lineup = this.api.lineup(id);
        const roster = this.players.byTeam(this.teamId());
        const convocation = this.canEdit() ? this.api.roster(id) : this.familyConvocations(id);
        return forkJoin({ lineup, roster, convocation }).pipe(
          catchError((error) => { this.error.set(requestError(error, 'Impossible de charger les détails du match.')); return of(null); }),
          finalize(() => this.detailsLoading.set(false)),
        );
      }),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((details) => {
      if (!details) return;
      this.roster.set(details.roster);
      this.lineup.set(details.lineup);
      this.setConvocation(details.convocation);
    });
  }

  private emptyDraft() {
    return { competition: '', homeTeam: '', awayTeam: '', venue: '', home: true, startsAt: '', endsAt: '' };
  }

  private familyConvocations(id: string) {
    const ids = this.selected()?.convocationPublished ? this.auth.currentUser()?.playerIds ?? [] : [];
    return ids.length ? forkJoin(ids.map((playerId) => this.api.ownConvocation(id, playerId))).pipe(
      map((entries) => entries.filter((entry): entry is ConvocationEntry => entry !== null)),
    ) : of<ConvocationEntry[]>([]);
  }

  chooseTeam(id: string): void {
    this.error.set('');
    this.createOpen.set(false);
    this.teamId.set(id);
  }

  select(id: string): void {
    if (id) this.error.set('');
    this.editingLineup.set(false);
    this.selectedId.set(id);
    this.draftFormation = this.selected()?.formation ?? '';
    this.scoreHome = this.selected()?.scoreHome ?? null;
    this.scoreAway = this.selected()?.scoreAway ?? null;
  }

  playerName(id: string): string {
    const player = this.roster().find((entry) => entry.id === id);
    return player ? `${player.firstName} ${player.lastName}` : `Joueur ${id.slice(0, 8)}`;
  }

  openNew(): void {
    this.editing.set(null);
    this.draft = this.emptyDraft();
    this.createOpen.set(true);
  }

  openEdit(fixture: MatchFixture): void {
    const { competition, homeTeam, awayTeam, venue, home, startsAt, endsAt } = fixture;
    this.editing.set(fixture);
    this.draft = { competition, homeTeam, awayTeam, venue, home, startsAt: localDateTime(startsAt), endsAt: localDateTime(endsAt) };
    this.createOpen.set(true);
  }

  createFixture(): void {
    const { competition, homeTeam, awayTeam, venue, home, startsAt, endsAt } = this.draft;
    const start = new Date(startsAt);
    const end = new Date(endsAt);
    const teamId = this.teamId();
    if (!competition.trim() || !homeTeam.trim() || !awayTeam.trim() || !venue.trim() || !(end > start)) {
      this.error.set('Renseignez le match et choisissez une heure de fin après le début.');
      return;
    }
    const input = {
      teamId, competition: competition.trim(), homeTeam: homeTeam.trim(), awayTeam: awayTeam.trim(),
      venue: venue.trim(), home, startsAt: start.toISOString(), endsAt: end.toISOString(),
    };
    const editing = this.editing();
    const request = editing ? this.api.update(editing, input) : this.api.create(input);
    this.commit(request, (fixture) => {
      this.draft = this.emptyDraft();
      this.createOpen.set(false);
      if (teamId !== this.teamId()) return;
      if (start.getFullYear() !== this.year()) {
        this.year.set(start.getFullYear());
        return;
      }
      this.fixtures.update((fixtures) => [...fixtures.filter((current) => current.id !== fixture.id), fixture]
        .sort((a, b) => a.startsAt.localeCompare(b.startsAt)));
      this.select(fixture.id);
    });
  }

  togglePlayer(id: string): void {
    this.draftRoster.update((old) => {
      const next = new Set(old);
      if (next.has(id)) next.delete(id);
      else next.add(id);
      return next;
    });
  }

  saveRoster(id: string): void {
    this.commit(this.api.saveRoster(id, [...this.draftRoster()]), (entries) => {
      if (this.selectedId() === id) this.setConvocation(entries);
    });
  }

  publish(id: string): void {
    this.commit(this.api.publish(id), (updated) => this.updateFixture(updated));
  }

  respond(id: string, playerId: string, status: ConvocationStatus): void {
    this.commit(this.api.respond(id, playerId, status), (updated) => {
      if (this.selectedId() !== id) return;
      this.convocation.update((current) => current.map((entry) => entry.playerId === playerId ? updated : entry));
      if (updated.status === 'UNAVAILABLE') this.lineup.update((slots) => slots.filter((slot) => slot.playerId !== playerId));
    });
  }

  editLineup(): void {
    this.draftLineup = this.lineup().map((slot) => ({ ...slot }));
    this.editingLineup.set(!this.editingLineup());
  }

  addSlot(): void {
    this.draftLineup = [...this.draftLineup, { playerId: '', jerseyNumber: 1, x: 50, y: 50, goalkeeper: false, captain: false }];
  }

  removeSlot(index: number): void {
    this.draftLineup = this.draftLineup.filter((_, position) => position !== index);
  }

  saveLineup(id: string): void {
    this.commit(this.api.saveLineup(id, this.draftLineup), (slots) => {
      if (this.selectedId() === id) {
        this.lineup.set(slots);
        this.editingLineup.set(false);
      }
      this.api.get(id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: (fixture) => this.updateFixture(fixture),
        error: (error) => this.error.set(requestError(error, 'Impossible d’actualiser le match.')),
      });
    });
  }

  saveFormation(id: string): void {
    this.commit(this.api.formation(id, this.draftFormation.trim()), (updated) => this.updateFixture(updated));
  }

  saveResult(id: string): void {
    if (this.scoreHome === null || this.scoreAway === null) return;
    this.commit(this.api.result(id, this.scoreHome, this.scoreAway), (updated) => this.updateFixture(updated));
  }

  cancel(id: string): void {
    if (window.confirm('Annuler ce match ?')) this.commit(this.api.cancel(id), (updated) => this.updateFixture(updated));
  }

  private setConvocation(entries: ConvocationEntry[]): void {
    this.convocation.set(entries);
    this.draftRoster.set(new Set(entries.map((entry) => entry.playerId)));
  }

  private updateFixture(updated: MatchFixture): void {
    this.fixtures.update((fixtures) => fixtures.map((fixture) => fixture.id === updated.id ? updated : fixture));
  }

  private commit<T>(request: Observable<T>, onSuccess: (value: T) => void): void {
    this.error.set('');
    this.busy.set(true);
    request.pipe(finalize(() => this.busy.set(false)), takeUntilDestroyed(this.destroyRef)).subscribe({
      next: onSuccess,
      error: (error) => this.error.set(requestError(error, 'Impossible de modifier le match.')),
    });
  }
}
