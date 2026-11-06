import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable, of } from 'rxjs';
import { delay } from 'rxjs/operators';
import { AttendanceEntry, SessionKind, TrainingSession } from '../models/training.model';
import { PlayerService } from './player.service';

interface SessionTemplate {
  dayOffset: number;
  time: string;
  category: string;
  title: string;
  location: string;
  kind: SessionKind;
}

const WEEK_TEMPLATE: SessionTemplate[] = [
  { dayOffset: 0, time: '17:00', category: 'U11', title: 'Entraînement', location: 'Terrain B', kind: 'other' },
  { dayOffset: 0, time: '17:30', category: 'U13', title: 'Entraînement', location: 'Terrain A', kind: 'other' },
  { dayOffset: 1, time: '18:00', category: 'U15', title: 'Entraînement', location: 'Terrain A', kind: 'mine' },
  { dayOffset: 2, time: '18:30', category: 'U17', title: 'Entraînement', location: 'Terrain A', kind: 'other' },
  { dayOffset: 2, time: '20:00', category: 'U19', title: 'Entraînement', location: 'Terrain A', kind: 'other' },
  { dayOffset: 3, time: '18:00', category: 'U15', title: 'Séance tactique', location: 'Terrain B', kind: 'mine' },
  { dayOffset: 5, time: '10:00', category: 'U9', title: 'Entraînement', location: 'Terrain B', kind: 'other' },
  { dayOffset: 5, time: '14:30', category: 'U15', title: 'Match U15 vs Atlas', location: 'Domicile', kind: 'match' },
];

const DAY_LABELS = ['Lun', 'Mar', 'Mer', 'Jeu', 'Ven', 'Sam', 'Dim'];

function toIso(date: Date): string {
  return date.toISOString().slice(0, 10);
}

function mondayOf(date: Date): Date {
  const d = new Date(date);
  const day = d.getDay();
  const diff = (day === 0 ? -6 : 1) - day;
  d.setDate(d.getDate() + diff);
  d.setHours(0, 0, 0, 0);
  return d;
}

const REFERENCE_TODAY = new Date(2026, 9, 27); // 27 oct 2026, Tuesday

const U15_ROSTER_ORDER = ['p1', 'p2', 'p3', 'p4', 'p5'];

@Injectable({ providedIn: 'root' })
export class TrainingService {
  private readonly playerService = inject(PlayerService);
  readonly today = REFERENCE_TODAY;
  private readonly _weekStart = signal<Date>(mondayOf(REFERENCE_TODAY));
  private readonly _selectedDate = signal<string>(toIso(REFERENCE_TODAY));
  private readonly _attendance = signal<Record<string, boolean>>({
    p1: true,
    p2: true,
    p3: true,
    p4: false,
    p5: true,
  });

  readonly weekStart = this._weekStart.asReadonly();
  readonly selectedDate = this._selectedDate.asReadonly();

  readonly weekDays = computed(() => {
    const start = this._weekStart();
    return Array.from({ length: 7 }, (_, i) => {
      const d = new Date(start);
      d.setDate(start.getDate() + i);
      return { date: toIso(d), label: DAY_LABELS[i], dayNumber: d.getDate() };
    });
  });

  readonly weekRangeLabel = computed(() => {
    const start = this._weekStart();
    const end = new Date(start);
    end.setDate(start.getDate() + 6);
    const fmt = (d: Date) => `${d.getDate()} ${d.toLocaleDateString('fr-FR', { month: 'short' }).replace('.', '')}`;
    return `${fmt(start)} au ${fmt(end)} ${end.getFullYear()}`;
  });

  readonly sessions = computed<TrainingSession[]>(() => {
    const start = this._weekStart();
    return WEEK_TEMPLATE.map((tpl, index) => {
      const d = new Date(start);
      d.setDate(start.getDate() + tpl.dayOffset);
      return {
        id: `sess-${toIso(d)}-${index}`,
        date: toIso(d),
        time: tpl.time,
        category: tpl.category,
        title: tpl.title,
        location: tpl.location,
        kind: tpl.kind,
      };
    });
  });

  readonly sessionsByDay = computed(() => {
    const map = new Map<string, TrainingSession[]>();
    for (const s of this.sessions()) {
      const arr = map.get(s.date) ?? [];
      arr.push(s);
      map.set(s.date, arr);
    }
    return map;
  });

  readonly selectedSession = computed<TrainingSession | undefined>(() => {
    const daySessions = this.sessionsByDay().get(this._selectedDate()) ?? [];
    return daySessions.find((s) => s.kind === 'mine') ?? daySessions[0];
  });

  readonly attendanceRoster = computed<AttendanceEntry[]>(() => {
    const state = this._attendance();
    return U15_ROSTER_ORDER.map((id) => {
      const player = this.playerService.players().find((p) => p.id === id)!;
      return {
        playerId: id,
        playerName: `${player.firstName} ${player.lastName}`,
        initials: player.initials,
        present: state[id] ?? true,
      };
    });
  });

  readonly presentCount = computed(() => Object.values(this._attendance()).filter(Boolean).length);

  goToPreviousWeek(): void {
    this._weekStart.update((d) => {
      const next = new Date(d);
      next.setDate(d.getDate() - 7);
      return next;
    });
  }

  goToNextWeek(): void {
    this._weekStart.update((d) => {
      const next = new Date(d);
      next.setDate(d.getDate() + 7);
      return next;
    });
  }

  selectDate(date: string): void {
    this._selectedDate.set(date);
  }

  toggleAttendance(playerId: string): void {
    this._attendance.update((state) => ({ ...state, [playerId]: !(state[playerId] ?? true) }));
  }

  listSessions(): Observable<TrainingSession[]> {
    return of(this.sessions()).pipe(delay(200));
  }
}
