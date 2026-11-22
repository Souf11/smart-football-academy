import { HttpBackend, HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import Keycloak from 'keycloak-js';
import { firstValueFrom, timeout } from 'rxjs';
import { AuthenticatedUser, UserRole } from '../models/user.model';

interface AuthConfig {
  issuer: string;
  webClientId: string;
  staffAcr: string;
}

export function internalPath(path: string | null, fallback = '/tableau-de-bord'): string {
  return path?.startsWith('/') && !path.startsWith('//') && !path.includes('\\') ? path : fallback;
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = new HttpClient(inject(HttpBackend));
  private readonly router = inject(Router);
  private readonly user = signal<AuthenticatedUser | null>(null);
  private readonly startupError = signal<string | null>(null);
  private startup?: Promise<void>;
  private client?: Keycloak;
  private staffAcr = '2';

  readonly currentUser = this.user.asReadonly();
  readonly error = this.startupError.asReadonly();
  readonly isAuthenticated = computed(() => this.user()?.accessReady === true);

  hasAnyRole(...roles: UserRole[]): boolean {
    return roles.some((role) => this.user()?.roles.includes(role));
  }

  initialize(): Promise<void> {
    return this.startup ??= this.connect().catch(() => {
      this.startupError.set('Le service de connexion est indisponible. Réessayez dans un instant.');
    });
  }

  private async connect(): Promise<void> {
    try {
      localStorage.removeItem('sfa.auth.accounts');
      localStorage.removeItem('sfa.auth.session');
      sessionStorage.removeItem('sfa.auth.session');
    } catch {
      // The provider also supports browser configurations with restricted storage.
    }
    const config = await firstValueFrom(this.http.get<AuthConfig>('/api/v1/auth/config').pipe(timeout(10000)));
    const issuer = new URL(config.issuer);
    const marker = issuer.pathname.lastIndexOf('/realms/');
    const loopback = ['localhost', '127.0.0.1', '[::1]'];
    const isLocalDevelopment = issuer.protocol === 'http:' && loopback.includes(issuer.hostname) &&
      loopback.includes(window.location.hostname);
    if ((!isLocalDevelopment && issuer.protocol !== 'https:') || issuer.username || issuer.password ||
        issuer.search || issuer.hash || marker < 0) {
      throw new Error('Émetteur OpenID Connect invalide.');
    }
    const realm = decodeURIComponent(issuer.pathname.slice(marker + '/realms/'.length).replace(/\/$/, ''));
    if (!realm || /[/\\?#]/.test(realm)) throw new Error('Émetteur OpenID Connect invalide.');
    const url = issuer.origin + issuer.pathname.slice(0, marker);
    this.staffAcr = config.staffAcr;
    const client = new Keycloak({ url, realm, clientId: config.webClientId });
    const signedIn = await client.init({
      onLoad: 'check-sso',
      flow: 'standard',
      pkceMethod: 'S256',
      checkLoginIframe: false,
    });
    this.client = client;
    if (signedIn) await this.loadUser();
  }

  private async readyClient(): Promise<Keycloak> {
    await this.initialize();
    if (this.startupError()) {
      this.startup = undefined;
      this.startupError.set(null);
      await this.initialize();
    }
    if (!this.client || this.startupError()) {
      throw new Error(this.startupError() ?? 'Impossible d’ouvrir le service de connexion.');
    }
    return this.client;
  }

  async login(returnPath: string | null, prompt?: 'login'): Promise<void> {
    const client = await this.readyClient();
    await client.login({
      redirectUri: this.returnUrl(returnPath),
      ...(prompt ? { prompt } : {}),
      ...(this.user()?.requiresTwoFactor ? { acrValues: this.staffAcr } : {}),
      locale: 'fr',
    });
  }

  async register(returnPath: string | null): Promise<void> {
    const client = await this.readyClient();
    await client.register({ redirectUri: this.returnUrl(returnPath), locale: 'fr' });
  }

  private returnUrl(path: string | null): string {
    const target = new URL('/connexion', window.location.origin);
    target.searchParams.set('returnUrl', internalPath(path));
    return target.toString();
  }

  async accessToken(): Promise<string | undefined> {
    const client = this.client;
    if (!client?.token) return undefined;
    try {
      await client.updateToken(30);
      return client.token;
    } catch {
      this.expireSession();
      return undefined;
    }
  }

  private async loadUser(): Promise<AuthenticatedUser> {
    const profile = await firstValueFrom(this.http.get<AuthenticatedUser>('/api/v1/auth/me', {
      headers: new HttpHeaders({ Authorization: `Bearer ${this.client?.token}` }),
    }).pipe(timeout(10000)));
    this.user.set(profile);
    return profile;
  }

  expireSession(): void {
    if (!this.user()) return;
    this.user.set(null);
    this.client?.clearToken();
    void this.router.navigate(['/connexion'], {
      queryParams: { returnUrl: this.router.url, session: 'expired' },
    });
  }

  async logout(returnPath?: string): Promise<void> {
    const redirectUri = returnPath ? this.returnUrl(returnPath) : new URL('/connexion', window.location.origin).toString();
    this.user.set(null);
    if (!this.client?.idToken) {
      window.location.replace(redirectUri);
      return;
    }
    await this.client.logout({ redirectUri });
  }
}
