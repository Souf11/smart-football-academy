import { Injectable, computed, signal } from '@angular/core';
import { Observable, of } from 'rxjs';
import { delay } from 'rxjs/operators';
import { Player } from '../models/player.model';

function initialsOf(first: string, last: string): string {
  return `${first.charAt(0)}${last.charAt(0)}`.toUpperCase();
}

function makePlayer(
  id: string,
  firstName: string,
  lastName: string,
  teamId: string,
  category: string,
  jerseyNumber: number,
  position: Player['position'],
  foot: Player['foot'],
  attendanceRate: number,
  dossierStatus: Player['dossierStatus']
): Player {
  return { id, firstName, lastName, initials: initialsOf(firstName, lastName), teamId, category, jerseyNumber, position, foot, attendanceRate, dossierStatus };
}

const U15: Player[] = [
  makePlayer('p1', 'Youssef', 'El Amrani', 'u15', 'U15', 10, 'Milieu', 'Droitier', 95, 'complet'),
  makePlayer('p2', 'Anas', 'Bennani', 'u15', 'U15', 9, 'Attaquant', 'Gaucher', 88, 'documents_manquants'),
  makePlayer('p3', 'Ilyas', 'Berrada', 'u15', 'U15', 1, 'Gardien', 'Droitier', 100, 'complet'),
  makePlayer('p4', 'Omar', 'Tazi', 'u15', 'U15', 4, 'Défenseur', 'Droitier', 92, 'complet'),
  makePlayer('p5', 'Mehdi', 'Alaoui', 'u15', 'U15', 8, 'Milieu', 'Gaucher', 84, 'consentement_attente'),
  makePlayer('p6', 'Rayan', 'Chraibi', 'u15', 'U15', 11, 'Attaquant', 'Droitier', 90, 'complet'),
  makePlayer('p7', 'Adam', 'Idrissi', 'u15', 'U15', 5, 'Défenseur', 'Gaucher', 93, 'complet'),
  makePlayer('p8', 'Zakaria', 'Fassi', 'u15', 'U15', 2, 'Défenseur', 'Droitier', 87, 'complet'),
  makePlayer('p9', 'Nabil', 'Ouazzani', 'u15', 'U15', 6, 'Milieu', 'Droitier', 81, 'complet'),
  makePlayer('p10', 'Soufiane', 'Karimi', 'u15', 'U15', 7, 'Attaquant', 'Gaucher', 89, 'documents_manquants'),
  makePlayer('p11', 'Hamza', 'Sabri', 'u15', 'U15', 3, 'Défenseur', 'Droitier', 96, 'complet'),
  makePlayer('p12', 'Yassine', 'Belhaj', 'u15', 'U15', 14, 'Attaquant', 'Droitier', 91, 'complet'),
  makePlayer('p13', 'Khalid', 'Rami', 'u15', 'U15', 15, 'Défenseur', 'Gaucher', 85, 'complet'),
  makePlayer('p14', 'Driss', 'Amine', 'u15', 'U15', 16, 'Milieu', 'Droitier', 94, 'complet'),
  makePlayer('p15', 'Reda', 'Lahlou', 'u15', 'U15', 12, 'Gardien', 'Droitier', 97, 'complet'),
  makePlayer('p16', 'Walid', 'Choukri', 'u15', 'U15', 13, 'Milieu', 'Gaucher', 79, 'documents_manquants'),
  makePlayer('p17', 'Amine', 'Lahrichi', 'u15', 'U15', 17, 'Attaquant', 'Droitier', 86, 'complet'),
  makePlayer('p18', 'Karim', 'Sentissi', 'u15', 'U15', 18, 'Défenseur', 'Droitier', 90, 'complet'),
  makePlayer('p19', 'Badr', 'Hajji', 'u15', 'U15', 19, 'Milieu', 'Droitier', 88, 'complet'),
  makePlayer('p20', 'Othmane', 'Ziani', 'u15', 'U15', 20, 'Attaquant', 'Gaucher', 83, 'consentement_attente'),
  makePlayer('p21', 'Jad', 'Mekouar', 'u15', 'U15', 21, 'Défenseur', 'Droitier', 91, 'complet'),
  makePlayer('p22', 'Taha', 'Benjelloun', 'u15', 'U15', 22, 'Gardien', 'Gaucher', 95, 'complet'),
];

const OTHERS: Player[] = [
  makePlayer('q1', 'Hamza', 'Idrissi', 'u9', 'U9', 3, 'Défenseur', 'Droitier', 96, 'complet'),
  makePlayer('q2', 'Ayoub', 'Naciri', 'u9', 'U9', 9, 'Attaquant', 'Gaucher', 94, 'complet'),
  makePlayer('q3', 'Yassine', 'Belhaj', 'u11', 'U11', 9, 'Attaquant', 'Droitier', 91, 'complet'),
  makePlayer('q4', 'Sami', 'Rguibi', 'u11', 'U11', 6, 'Milieu', 'Droitier', 88, 'complet'),
  makePlayer('q5', 'Khalid', 'Rami', 'u13', 'U13', 5, 'Défenseur', 'Gaucher', 85, 'complet'),
  makePlayer('q6', 'Fouad', 'Belkadi', 'u13', 'U13', 10, 'Milieu', 'Droitier', 90, 'complet'),
  makePlayer('q7', 'Driss', 'Amine', 'u17', 'U17', 10, 'Milieu', 'Droitier', 94, 'complet'),
  makePlayer('q8', 'Anouar', 'Ghazi', 'u17', 'U17', 1, 'Gardien', 'Droitier', 92, 'complet'),
  makePlayer('q9', 'Reda', 'Lahlou', 'u19', 'U19', 1, 'Gardien', 'Droitier', 97, 'complet'),
  makePlayer('q10', 'Mounir', 'Taibi', 'u19', 'U19', 8, 'Milieu', 'Gaucher', 89, 'complet'),
];

const PLAYERS: Player[] = [...U15, ...OTHERS];

@Injectable({ providedIn: 'root' })
export class PlayerService {
  private readonly _players = signal<Player[]>(PLAYERS);
  readonly players = this._players.asReadonly();

  readonly totalCount = computed(() => this._players().length);

  countByCategory(category: string): number {
    return this._players().filter((p) => p.category === category).length;
  }

  list(category?: string, query?: string): Observable<Player[]> {
    let result = this._players();
    if (category && category !== 'Toutes') {
      result = result.filter((p) => p.category === category);
    }
    if (query && query.trim()) {
      const q = query.trim().toLowerCase();
      result = result.filter((p) => `${p.firstName} ${p.lastName}`.toLowerCase().includes(q));
    }
    return of(result).pipe(delay(250));
  }

  byTeam(teamId: string): Player[] {
    return this._players().filter((p) => p.teamId === teamId);
  }

  get(id: string): Observable<Player | undefined> {
    return of(this._players().find((p) => p.id === id)).pipe(delay(200));
  }
}
