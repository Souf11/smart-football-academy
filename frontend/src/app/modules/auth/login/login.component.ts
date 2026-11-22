import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { AuthCardShellComponent } from '../../../shared/ui/auth-card-shell/auth-card-shell.component';
import { AuthAlertComponent } from '../../../shared/ui/auth-alert/auth-alert.component';

@Component({
  selector: 'sfa-login',
  standalone: true,
  imports: [RouterLink, AuthCardShellComponent, AuthAlertComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sfa-auth-card-shell [showBack]="false">
      <h1 class="font-display text-3xl font-bold text-night-900">Connexion</h1>

      @if (auth.currentUser(); as user) {
        <p class="mt-3 text-sm text-night-900/70">{{ user.email }}</p>
        @if (user.requiresTwoFactor) {
          <p class="mt-3 text-sm text-night-900/70">Terminez la vérification en deux étapes pour accéder à l’académie.</p>
          <button type="button" class="btn-primary mt-5 w-full" [disabled]="busy()" (click)="connect(true)">
            Vérifier mon identité
          </button>
        } @else if (user.requiresAcademyAssignment) {
          <p class="mt-3 text-sm text-night-900/70">
            Votre compte doit être rattaché à une académie. Ouvrez l’invitation reçue ou contactez votre administrateur.
          </p>
        } @else {
          <p class="mt-3 text-sm text-night-900/70">
            Aucun rôle ne vous a été attribué dans cette académie. Contactez votre administrateur.
          </p>
        }
        <button type="button" class="btn-secondary mt-3 w-full" (click)="logout()">Se déconnecter</button>
      } @else {
        <p class="mt-3 text-sm text-night-900/70">Accédez à votre espace joueur, parent ou staff.</p>
        @if (expired) {
          <div class="mt-4"><sfa-auth-alert tone="error">Votre session a expiré. Reconnectez-vous.</sfa-auth-alert></div>
        }
        <button type="button" class="btn-primary mt-5 w-full" [disabled]="busy()" (click)="connect()">
          {{ busy() ? 'Connexion…' : 'Se connecter' }}
        </button>
        <div class="mt-5 flex flex-wrap justify-between gap-3 text-sm font-semibold text-pitch">
          <a routerLink="/inscription" [queryParams]="{ returnUrl }">Créer un compte</a>
          <a routerLink="/mot-de-passe-oublie" [queryParams]="{ returnUrl }">Mot de passe oublié ?</a>
        </div>
      }

      @if (error() || auth.error(); as message) {
        <div class="mt-4"><sfa-auth-alert tone="error">{{ message }}</sfa-auth-alert></div>
      }
    </sfa-auth-card-shell>
  `,
})
export class LoginComponent {
  readonly auth = inject(AuthService);
  private readonly params = inject(ActivatedRoute).snapshot.queryParamMap;
  readonly returnUrl = this.params.get('returnUrl');
  readonly expired = this.params.get('session') === 'expired';
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);

  async connect(verify = false): Promise<void> {
    this.busy.set(true);
    this.error.set(null);
    try {
      await this.auth.login(this.returnUrl, verify ? 'login' : undefined);
    } catch {
      this.error.set('Impossible d’ouvrir le service de connexion.');
    } finally {
      this.busy.set(false);
    }
  }

  logout(): void {
    void this.auth.logout().catch(() => this.error.set('Impossible de terminer la déconnexion.'));
  }
}
