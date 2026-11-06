export type UserRole = 'admin' | 'coach' | 'parent' | 'player';

export interface AuthenticatedUser {
  id: string;
  firstName: string;
  lastName: string;
  email: string;
  phone?: string;
  role: UserRole;
  teamIds: string[];
  requiresTwoFactor: boolean;
}

export interface LoginCredentials {
  identifier: string;
  channel: 'email' | 'phone';
  password: string;
  rememberMe: boolean;
}

export interface SignupPayload {
  profile: 'parent' | 'player';
  firstName: string;
  lastName: string;
  email: string;
  phone: string;
  password: string;
}
