import { Injectable, computed, signal } from '@angular/core';
import { Observable, from, of, throwError } from 'rxjs';
import { delay, map, switchMap, tap } from 'rxjs/operators';
import { AuthenticatedUser, LoginCredentials, SignupPayload, UserRole } from '../models/user.model';

interface StoredAccount extends AuthenticatedUser {
  passwordHash: string;
}

const STORAGE_KEY = 'sfa.auth.session';
const ACCOUNTS_KEY = 'sfa.auth.accounts';

// No backend exists yet: accounts are seeded client-side for the prototype, so only
// the SHA-256 digest is kept in source/storage, never the plaintext password.
async function sha256Hex(value: string): Promise<string> {
  const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(value));
  return Array.from(new Uint8Array(digest))
    .map((byte) => byte.toString(16).padStart(2, '0'))
    .join('');
}

const SEED_ACCOUNTS: StoredAccount[] = [
  {
    id: 'usr-karim',
    firstName: 'Karim',
    lastName: 'B.',
    email: 'karim@exemple.ma',
    phone: '+212612345678',
    role: 'coach',
    teamIds: ['u15'],
    requiresTwoFactor: true,
    passwordHash: 'a13a64abe7e1f9a8668cf47073eb74d0d095ae93fc413e089cb780ee68a3f469',
  },
  {
    id: 'usr-direction',
    firstName: 'Salma',
    lastName: 'Admin',
    email: 'direction@exemple.ma',
    phone: '+212600000000',
    role: 'admin',
    teamIds: ['u9', 'u11', 'u13', 'u15', 'u17', 'u19'],
    requiresTwoFactor: true,
    passwordHash: 'a13a64abe7e1f9a8668cf47073eb74d0d095ae93fc413e089cb780ee68a3f469',
  },
];

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly _currentUser = signal<AuthenticatedUser | null>(this.restoreSession());
  private readonly _pendingUser = signal<AuthenticatedUser | null>(null);

  readonly currentUser = this._currentUser.asReadonly();
  readonly isAuthenticated = computed(() => this._currentUser() !== null);
  readonly pendingTwoFactorUser = this._pendingUser.asReadonly();

  private get accounts(): StoredAccount[] {
    const raw = localStorage.getItem(ACCOUNTS_KEY);
    if (!raw) {
      localStorage.setItem(ACCOUNTS_KEY, JSON.stringify(SEED_ACCOUNTS));
      return [...SEED_ACCOUNTS];
    }
    try {
      return JSON.parse(raw) as StoredAccount[];
    } catch {
      return [...SEED_ACCOUNTS];
    }
  }

  private persistAccounts(accounts: StoredAccount[]): void {
    localStorage.setItem(ACCOUNTS_KEY, JSON.stringify(accounts));
  }

  login(credentials: LoginCredentials): Observable<{ requiresTwoFactor: boolean }> {
    const identifier = credentials.identifier.trim().toLowerCase();
    const account = this.accounts.find((a) =>
      credentials.channel === 'email'
        ? a.email.toLowerCase() === identifier
        : a.phone?.replace(/\s+/g, '') === credentials.identifier.replace(/\s+/g, '')
    );

    if (!account) {
      return throwError(() => new Error('Adresse e-mail/téléphone ou mot de passe incorrect.')).pipe(delay(500));
    }

    return from(sha256Hex(credentials.password)).pipe(
      delay(650),
      switchMap((passwordHash) => {
        if (passwordHash !== account.passwordHash) {
          return throwError(() => new Error('Adresse e-mail/téléphone ou mot de passe incorrect.'));
        }
        if (account.requiresTwoFactor) {
          this._pendingUser.set(this.stripPassword(account));
        } else {
          this.completeSession(this.stripPassword(account), credentials.rememberMe);
        }
        return of({ requiresTwoFactor: account.requiresTwoFactor });
      })
    );
  }

  verifyTwoFactor(code: string, rememberMe = true): Observable<AuthenticatedUser> {
    const pending = this._pendingUser();
    if (!pending) {
      return throwError(() => new Error('Session de vérification expirée, reconnectez-vous.'));
    }
    if (!/^\d{6}$/.test(code)) {
      return throwError(() => new Error('Le code doit contenir 6 chiffres.')).pipe(delay(400));
    }
    return of(pending).pipe(
      delay(600),
      tap((user) => {
        this._pendingUser.set(null);
        this.completeSession(user, rememberMe);
      })
    );
  }

  signup(payload: SignupPayload): Observable<AuthenticatedUser> {
    const accounts = this.accounts;
    if (accounts.some((a) => a.email.toLowerCase() === payload.email.toLowerCase())) {
      return throwError(() => new Error('Un compte existe déjà avec cette adresse e-mail.')).pipe(delay(400));
    }
    const role: UserRole = payload.profile === 'parent' ? 'parent' : 'player';

    return from(sha256Hex(payload.password)).pipe(
      delay(700),
      map(
        (passwordHash): StoredAccount => ({
          id: `usr-${Date.now()}`,
          firstName: payload.firstName,
          lastName: payload.lastName,
          email: payload.email,
          phone: payload.phone,
          role,
          teamIds: [],
          requiresTwoFactor: false,
          passwordHash,
        })
      ),
      tap((newAccount) => this.persistAccounts([...accounts, newAccount])),
      map((newAccount) => this.stripPassword(newAccount))
    );
  }

  requestPasswordReset(email: string): Observable<void> {
    return of(void 0).pipe(delay(700));
  }

  logout(): void {
    this._currentUser.set(null);
    this._pendingUser.set(null);
    localStorage.removeItem(STORAGE_KEY);
    sessionStorage.removeItem(STORAGE_KEY);
  }

  private completeSession(user: AuthenticatedUser, rememberMe: boolean): void {
    this._currentUser.set(user);
    const payload = JSON.stringify(user);
    if (rememberMe) {
      localStorage.setItem(STORAGE_KEY, payload);
    } else {
      sessionStorage.setItem(STORAGE_KEY, payload);
    }
  }

  private restoreSession(): AuthenticatedUser | null {
    const raw = localStorage.getItem(STORAGE_KEY) ?? sessionStorage.getItem(STORAGE_KEY);
    if (!raw) return null;
    try {
      return JSON.parse(raw) as AuthenticatedUser;
    } catch {
      return null;
    }
  }

  private stripPassword(account: StoredAccount): AuthenticatedUser {
    const { passwordHash: _passwordHash, ...rest } = account;
    return rest;
  }
}
