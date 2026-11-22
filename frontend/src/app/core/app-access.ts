import { UserRole } from './models/user.model';

type Feature = 'players' | 'payments' | 'medical' | 'video' | 'invitations';

export const FEATURE_ROLES: Record<Feature, UserRole[]> = {
  players: ['admin', 'technical_director', 'coach', 'medical', 'parent', 'player'],
  payments: ['admin', 'parent', 'player'],
  medical: ['medical', 'coach', 'technical_director', 'parent', 'player'],
  video: ['admin', 'technical_director', 'coach', 'medical', 'analyst', 'parent', 'player'],
  invitations: ['admin'],
};
