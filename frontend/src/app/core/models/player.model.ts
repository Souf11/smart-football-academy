export const PLAYER_POSITIONS = ['Gardien', 'Défenseur', 'Milieu', 'Attaquant'] as const;
export const PLAYER_FEET = ['Droitier', 'Gaucher', 'Ambidextre'] as const;
export const PLAYER_CATEGORIES = ['U9', 'U10', 'U11', 'U12', 'U13', 'U14', 'U15', 'U16', 'U17', 'U18', 'U19'];

export type PlayerPosition = typeof PLAYER_POSITIONS[number];
export type PreferredFoot = typeof PLAYER_FEET[number];
export type DossierStatus = 'complet' | 'documents_manquants' | 'consentement_attente';

export interface PlayerInput {
  firstName: string;
  lastName: string;
  birthDate: string;
  teamId: string | null;
  category: string;
  jerseyNumber: number;
  position: PlayerPosition;
  foot: PreferredFoot;
  subject?: string | null;
  photoKey?: string | null;
  version?: number;
}

export interface Player extends PlayerInput {
  id: string;
  initials: string;
  teamIds: string[];
  dossierStatus: DossierStatus;
  enrollmentStatus: 'PENDING' | 'ACTIVE' | 'SUSPENDED' | 'CANCELLED';
  adminApproved: boolean;
  version: number;
}

export interface PlayerDocument {
  id: string;
  type: 'LICENSE' | 'MEDICAL_CERTIFICATE' | 'IDENTITY' | 'OTHER';
  fileName: string;
  expiresOn: string | null;
  scanStatus: string;
}

export interface PlayerConsent {
  id: string;
  purpose: 'ACCOUNT' | 'VIDEO_CAPTURE' | 'AI_ANALYSIS' | 'PUBLIC_PROFILE';
  granted: boolean;
  recordedAt: string;
  policyVersion: string;
}

export const DOSSIER_LABELS: Record<DossierStatus, string> = {
  complet: 'Complet',
  documents_manquants: 'Documents manquants',
  consentement_attente: 'Consentement en attente',
};
