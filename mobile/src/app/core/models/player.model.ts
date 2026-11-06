export type PlayerPosition = 'Gardien' | 'Défenseur' | 'Milieu' | 'Attaquant';
export type PreferredFoot = 'Droitier' | 'Gaucher';
export type DossierStatus = 'complet' | 'documents_manquants' | 'consentement_attente';

export interface Player {
  id: string;
  firstName: string;
  lastName: string;
  initials: string;
  teamId: string;
  category: string;
  jerseyNumber: number;
  position: PlayerPosition;
  foot: PreferredFoot;
  attendanceRate: number;
  dossierStatus: DossierStatus;
}

export const DOSSIER_LABELS: Record<DossierStatus, string> = {
  complet: 'Complet',
  documents_manquants: 'Documents manquants',
  consentement_attente: 'Consentement en attente',
};
