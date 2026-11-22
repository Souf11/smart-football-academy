import { HttpClient } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { apiErrorMessage } from '../../../core/api/api-error';
import { AuthService } from '../../../core/services/auth.service';
import { AuthAlertComponent } from '../../../shared/ui/auth-alert/auth-alert.component';
import { AuthCardShellComponent } from '../../../shared/ui/auth-card-shell/auth-card-shell.component';

@Component({
  selector: 'sfa-accept-invitation',
  standalone: true,
  imports: [RouterLink, AuthCardShellComponent, AuthAlertComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sfa-auth-card-shell>
      <h1 class="font-display text-3xl font-bold text-night-900">Rejoindre l’académie</h1>
      @if (auth.currentUser(); as user) {
        <p class="mt-3 text-sm text-night-900/70">Vous êtes connecté avec {{ user.email }}.</p>
        @if (accepted()) {
          <p class="mt-3 text-sm text-night-900/70">Invitation acceptée. Reconnectez-vous pour accéder à l’académie.</p>
        }
        <button type="button" class="btn-primary mt-5 w-full" [disabled]="busy()" (click)="accept()">
          {{ accepted() ? 'Se reconnecter' : (busy() ? 'Acceptation…' : 'Accepter l’invitation') }}
        </button>
        <button type="button" class="btn-secondary mt-3 w-full" (click)="logout()">Changer de compte</button>
      } @else {
        <p class="mt-3 text-sm text-night-900/70">Connectez-vous avec l’adresse e-mail à laquelle l’invitation a été envoyée.</p>
        <a class="btn-primary mt-5 w-full" routerLink="/connexion" [queryParams]="{ returnUrl }">Se connecter</a>
        <a class="btn-secondary mt-3 w-full" routerLink="/inscription" [queryParams]="{ returnUrl }">Créer un compte</a>
      }
      @if (error() || auth.error(); as message) {
        <div class="mt-4"><sfa-auth-alert tone="error">{{ message }}</sfa-auth-alert></div>
      }
    </sfa-auth-card-shell>
  `,
})
export class AcceptInvitationComponent {
  readonly auth = inject(AuthService);
  private readonly http = inject(HttpClient);
  private readonly params = inject(ActivatedRoute).snapshot.paramMap;
  readonly returnUrl = window.location.pathname;
  readonly accepted = signal(false);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);

  async accept(): Promise<void> {
    const academyId = this.params.get('academyId');
    const token = this.params.get('token');
    if (!academyId || !/^[0-9a-f-]{36}$/i.test(academyId) || !token || !/^[\w-]{43}$/.test(token)) {
      this.error.set('Ce lien d’invitation est invalide.');
      return;
    }

    this.busy.set(true);
    this.error.set(null);
    try {
      if (!this.accepted()) {
        await firstValueFrom(this.http.post(`/api/v1/invitations/${academyId}/${token}/accept`, {}));
        this.accepted.set(true);
      }
      await this.auth.login('/tableau-de-bord', 'login');
    } catch (error) {
      this.error.set(apiErrorMessage(error, this.accepted()
        ? 'Impossible d’ouvrir le service de connexion.'
        : 'Impossible de valider l’invitation avec ce compte.'));
    } finally {
      this.busy.set(false);
    }
  }

  logout(): void {
    void this.auth.logout(this.returnUrl).catch(() => this.error.set('Impossible de terminer la déconnexion.'));
  }
}
