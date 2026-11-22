export type UserRole = 'super_admin' | 'admin' | 'technical_director' | 'coach' | 'medical' | 'analyst' | 'parent' | 'player' | 'scout';

export interface AuthenticatedUser {
  id: string;
  firstName: string;
  lastName: string;
  email: string | null;
  phone: string | null;
  role: UserRole | null;
  roles: UserRole[];
  teamIds: string[];
  playerIds: string[];
  academyId: string | null;
  requiresTwoFactor: boolean;
  staffMfaRequired: boolean;
  mfaVerified: boolean;
  requiresAcademyAssignment: boolean;
  accessReady: boolean;
}
