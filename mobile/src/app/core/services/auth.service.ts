import { HttpBackend, HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { Injectable, NgZone, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { App } from '@capacitor/app';
import { Browser } from '@capacitor/browser';
import { Capacitor } from '@capacitor/core';
import { NavController } from '@ionic/angular/standalone';
import { sha256 } from '@noble/hashes/sha2';
import { firstValueFrom, timeout } from 'rxjs';
import { API_BASE, apiError, apiUrl } from '../api/api';
import { AuthenticatedUser, UserRole } from '../models/user.model';

interface Config {
  issuer: string;
  mobileClientId: string;
  staffAcr: string;
}

interface Discovery {
  issuer: string;
  authorization_endpoint: string;
  token_endpoint: string;
  end_session_endpoint: string;
}

interface Provider {
  config: Config;
  metadata: Discovery;
}

interface TokenResponse {
  access_token: string;
  refresh_token: string;
  id_token?: string;
  expires_in: number;
}

interface Session {
  accessToken: string;
  refreshToken: string;
  idToken?: string;
  expiresAt: number;
}

interface PendingLogin {
  state: string;
  verifier: string;
  redirectUri: string;
  returnUrl: string;
  createdAt: number;
}

type LoginMode = 'login' | 'register' | 'reset' | 'mfa';

const SESSION_KEY = 'sfa.mobile.oidc.session';
const PENDING_KEY = 'sfa.mobile.oidc.pending';
const NATIVE_CALLBACK = 'com.smartfootball.academy://oidc/retour';
const DEFAULT_ROUTE = '/tabs/accueil';

function base64Url(input: Uint8Array): string {
  return btoa(String.fromCharCode(...input)).replaceAll('+', '-').replaceAll('/', '_').replaceAll('=', '');
}

function randomKey(): string {
  return base64Url(crypto.getRandomValues(new Uint8Array(32)));
}

function localRoute(route: string | null | undefined): string {
  return route && /^\/(?![\\/])/.test(route) ? route : DEFAULT_ROUTE;
}

function openIdIssuer(value: string): URL {
  const issuer = new URL(value);
  const loopback = ['localhost', '127.0.0.1', '[::1]'];
  const isLocalDevelopment = !Capacitor.isNativePlatform() && issuer.protocol === 'http:' &&
    loopback.includes(issuer.hostname) && loopback.includes(location.hostname);
  if ((!isLocalDevelopment && issuer.protocol !== 'https:') || issuer.username || issuer.password ||
      issuer.search || issuer.hash) {
    throw new Error('Le fournisseur de connexion est mal configuré.');
  }
  return issuer;
}

function checkDiscovery(issuer: URL, metadata: Discovery): void {
  const basePath = `${issuer.pathname.replace(/\/$/, '')}/protocol/openid-connect/`;
  const endpoints = [
    [metadata.authorization_endpoint, 'auth'],
    [metadata.token_endpoint, 'token'],
    [metadata.end_session_endpoint, 'logout'],
  ];
  for (const [value, path] of endpoints) {
    const url = new URL(value);
    if (url.origin !== issuer.origin || url.pathname !== basePath + path ||
        url.username || url.password || url.search || url.hash) {
      throw new Error('Le fournisseur de connexion est mal configuré.');
    }
  }
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = new HttpClient(inject(HttpBackend));
  private readonly router = inject(Router);
  private readonly nav = inject(NavController);
  private readonly zone = inject(NgZone);
  private readonly pendingUser = signal<AuthenticatedUser | null>(null);
  private readonly current = signal<AuthenticatedUser | null>(null);
  private readonly errorState = signal<string | null>(null);
  private session = this.read<Session>(SESSION_KEY);
  private providerRequest?: Promise<Provider>;
  private refreshRequest?: Promise<string | null>;
  private restoreRequest?: Promise<boolean>;
  private generation = 0;
  private logoutState?: string;

  readonly currentUser = this.current.asReadonly();
  readonly pending = this.pendingUser.asReadonly();
  readonly error = this.errorState.asReadonly();
  readonly isAuthenticated = computed(() => this.current()?.accessReady === true);

  private get pendingStorage(): Storage {
    return Capacitor.isNativePlatform() ? localStorage : sessionStorage;
  }

  constructor() {
    try {
      localStorage.removeItem('sfa.auth.accounts');
      localStorage.removeItem('sfa.auth.session');
      sessionStorage.removeItem('sfa.auth.session');
    } catch {
      // Restricted storage should not block app startup.
    }
    if (Capacitor.isNativePlatform()) {
      void App.addListener('appUrlOpen', ({ url }) => this.handleNativeCallback(url));
      void App.getLaunchUrl().then((event) => {
        if (event?.url) this.handleNativeCallback(event.url);
      });
    }
  }

  hasRole(...roles: UserRole[]): boolean {
    return this.current()?.roles.some((role) => roles.includes(role)) ?? false;
  }

  restore(): Promise<boolean> {
    if (this.current()) return Promise.resolve(true);
    if (!this.session || this.pendingUser()) return Promise.resolve(false);
    return this.restoreRequest ??= this.loadUser().then(() => this.isAuthenticated()).catch((error) => {
      this.errorState.set(apiError(error));
      return false;
    }).finally(() => { this.restoreRequest = undefined; });
  }

  async start(mode: LoginMode = 'login', returnUrl?: string | null): Promise<void> {
    this.errorState.set(null);
    this.logoutState = undefined;
    const { config, metadata } = await this.provider();
    const state = randomKey();
    const verifier = randomKey();
    const digest = sha256(new TextEncoder().encode(verifier));
    const redirectUri = Capacitor.isNativePlatform() ? NATIVE_CALLBACK : new URL('/connexion/retour', location.origin).href;
    const pending: PendingLogin = { state, verifier, redirectUri, returnUrl: localRoute(returnUrl), createdAt: Date.now() };
    this.pendingStorage.setItem(PENDING_KEY, JSON.stringify(pending));

    const authorization = new URL(metadata.authorization_endpoint);
    if (mode === 'register') authorization.pathname = authorization.pathname.replace(/\/auth$/, '/registrations');
    if (mode === 'reset') authorization.pathname = authorization.pathname.replace(/\/auth$/, '/forgot-credentials');
    authorization.search = new URLSearchParams({
      client_id: config.mobileClientId,
      redirect_uri: redirectUri,
      response_type: 'code',
      scope: 'openid',
      state,
      code_challenge: base64Url(digest),
      code_challenge_method: 'S256',
      ui_locales: 'fr',
    }).toString();
    if (mode === 'mfa') {
      authorization.searchParams.set('acr_values', config.staffAcr);
      authorization.searchParams.set('prompt', 'login');
    }
    if (Capacitor.isNativePlatform()) await Browser.open({ url: authorization.href });
    else location.assign(authorization.href);
  }

  async finish(params: URLSearchParams): Promise<string> {
    const pending = this.read<PendingLogin>(PENDING_KEY, true);
    if (!pending || params.get('state') !== pending.state || Date.now() - pending.createdAt > 30 * 60 * 1000) {
      throw new Error('La connexion a expiré. Veuillez réessayer.');
    }
    this.pendingStorage.removeItem(PENDING_KEY);
    const code = params.get('code');
    if (!code || params.has('error')) throw new Error('Connexion interrompue. Veuillez réessayer.');
    const { config } = await this.provider();
    const tokens = await this.exchange({
      grant_type: 'authorization_code',
      client_id: config.mobileClientId,
      code,
      code_verifier: pending.verifier,
      redirect_uri: pending.redirectUri,
    });
    this.generation++;
    this.persist(tokens);
    await this.loadUser();
    return this.isAuthenticated() ? pending.returnUrl : '/connexion';
  }

  async accessToken(rejected?: string): Promise<string | null> {
    if (!this.session) return null;
    if (this.session.accessToken !== rejected && this.session.expiresAt - Date.now() > 30_000) return this.session.accessToken;
    if (this.refreshRequest) return this.refreshRequest;
    const original = this.session;
    const generation = this.generation;
    return this.refreshRequest = this.provider().then(({ config }) => this.exchange({
      grant_type: 'refresh_token',
      client_id: config.mobileClientId,
      refresh_token: original.refreshToken,
    })).then((tokens) => {
      if (generation !== this.generation) return null;
      this.persist(tokens, original.idToken);
      return this.session!.accessToken;
    }).catch((error) => {
      if (generation === this.generation && error instanceof HttpErrorResponse && [400, 401].includes(error.status)) {
        void this.expire();
        return null;
      }
      throw error;
    }).finally(() => { this.refreshRequest = undefined; });
  }

  async manageAccount(): Promise<void> {
    const { config } = await this.provider();
    const url = `${config.issuer}/account/`;
    if (Capacitor.isNativePlatform()) await Browser.open({ url });
    else location.assign(url);
  }

  async logout(): Promise<void> {
    const idToken = this.session?.idToken;
    await this.expire();
    if (!idToken) return;
    try {
      const { config, metadata } = await this.provider();
      const endpoint = new URL(metadata.end_session_endpoint);
      endpoint.searchParams.set('client_id', config.mobileClientId);
      endpoint.searchParams.set('id_token_hint', idToken);
      endpoint.searchParams.set('post_logout_redirect_uri', Capacitor.isNativePlatform() ? NATIVE_CALLBACK : new URL('/connexion', location.origin).href);
      if (Capacitor.isNativePlatform()) {
        this.logoutState = randomKey();
        endpoint.searchParams.set('state', this.logoutState);
        await Browser.open({ url: endpoint.href });
      } else {
        location.assign(endpoint.href);
      }
    } catch (error) {
      this.logoutState = undefined;
      this.errorState.set(apiError(error));
    }
  }

  async expire(): Promise<void> {
    this.generation++;
    this.session = null;
    this.current.set(null);
    this.pendingUser.set(null);
    try {
      sessionStorage.removeItem(SESSION_KEY);
      this.pendingStorage.removeItem(PENDING_KEY);
    } catch {
      // The in-memory session is already cleared.
    }
    await this.nav.navigateRoot('/connexion', { replaceUrl: true });
  }

  private handleNativeCallback(url: string): void {
    let received: URL;
    try {
      received = new URL(url);
    } catch {
      return;
    }
    if (`${received.protocol}//${received.host}${received.pathname}` !== NATIVE_CALLBACK) return;
    if (received.username || received.password || received.hash) return;
    const state = received.searchParams.get('state');
    if (!state) return;
    const isLogout = state === this.logoutState;
    if (!isLogout && this.read<PendingLogin>(PENDING_KEY, true)?.state !== state) return;
    this.zone.run(() => {
      void Browser.close().catch(() => undefined);
      if (isLogout) {
        this.logoutState = undefined;
        return;
      }
      void this.finish(received.searchParams)
        .then((route) => this.router.navigateByUrl(route, { replaceUrl: true }))
        .catch((error) => {
          this.errorState.set(apiError(error));
          void this.router.navigateByUrl('/connexion', { replaceUrl: true });
        });
    });
  }

  private async loadUser(): Promise<void> {
    const generation = this.generation;
    const token = await this.accessToken();
    if (!token) return;
    const get = (accessToken: string) => firstValueFrom(this.http.get<AuthenticatedUser>(apiUrl('/auth/me'), {
      headers: { Authorization: `Bearer ${accessToken}` },
    }));
    const user = await get(token).catch(async (error) => {
      if (!(error instanceof HttpErrorResponse) || error.status !== 401) throw error;
      const refreshed = await this.accessToken(token);
      if (!refreshed) throw error;
      return get(refreshed);
    });
    if (generation !== this.generation) return;
    this.current.set(user.accessReady ? user : null);
    this.pendingUser.set(user.accessReady ? null : user);
  }

  private provider(): Promise<Provider> {
    if (Capacitor.isNativePlatform() && !API_BASE.startsWith('https://')) {
      return Promise.reject(new Error('L’adresse HTTPS du serveur doit être configurée pour cette application.'));
    }
    return this.providerRequest ??= firstValueFrom(this.http.get<Config>(apiUrl('/auth/config')).pipe(timeout(10000))).then(async (config) => {
      const issuer = openIdIssuer(config.issuer);
      const discoveryUrl = `${issuer.origin}${issuer.pathname.replace(/\/$/, '')}/.well-known/openid-configuration`;
      const metadata = await firstValueFrom(this.http.get<Discovery>(discoveryUrl).pipe(timeout(10000)));
      if (metadata.issuer !== config.issuer) throw new Error('Le fournisseur de connexion est mal configuré.');
      checkDiscovery(issuer, metadata);
      return { config, metadata };
    }).catch((error) => {
      this.providerRequest = undefined;
      throw error;
    });
  }

  private async exchange(fields: Record<string, string>): Promise<TokenResponse> {
    const { metadata } = await this.provider();
    return firstValueFrom(this.http.post<TokenResponse>(metadata.token_endpoint, new HttpParams({ fromObject: fields })));
  }

  private persist(tokens: TokenResponse, previousIdToken?: string): void {
    this.session = {
      accessToken: tokens.access_token,
      refreshToken: tokens.refresh_token,
      idToken: tokens.id_token ?? previousIdToken,
      expiresAt: Date.now() + tokens.expires_in * 1000,
    };
    sessionStorage.setItem(SESSION_KEY, JSON.stringify(this.session));
  }

  private read<T>(key: string, pending = false): T | null {
    try {
      const storage = pending ? this.pendingStorage : sessionStorage;
      return JSON.parse(storage.getItem(key) ?? 'null') as T | null;
    } catch {
      return null;
    }
  }
}
