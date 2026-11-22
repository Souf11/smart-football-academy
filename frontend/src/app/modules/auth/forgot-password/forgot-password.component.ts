import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { AuthCardShellComponent } from '../../../shared/ui/auth-card-shell/auth-card-shell.component';
import { AuthAlertComponent } from '../../../shared/ui/auth-alert/auth-alert.component';

@Component({
  selector: 'sfa-forgot-password',
  standalone: true,
  imports: [AuthCardShellComponent, AuthAlertComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sfa-auth-card-shell [returnUrl]="returnUrl">
      <h1 class="font-display text-3xl font-bold text-night-900">Mot de passe oublié</h1>
      <p class="mt-3 text-sm text-night-900/70">
        Sur la page de connexion, sélectionnez « Mot de passe oublié ? » et saisissez votre adresse e-mail.
      </p>
      <button type="button" class="btn-primary mt-5 w-full" [disabled]="busy()" (click)="openLogin()">
        Ouvrir la page de connexion
      </button>
      @if (error() || auth.error(); as message) {
        <div class="mt-4"><sfa-auth-alert tone="error">{{ message }}</sfa-auth-alert></div>
      }
    </sfa-auth-card-shell>
  `,
})
export class ForgotPasswordComponent {
  readonly auth = inject(AuthService);
  readonly returnUrl = inject(ActivatedRoute).snapshot.queryParamMap.get('returnUrl');
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);

  async openLogin(): Promise<void> {
    this.busy.set(true);
    this.error.set(null);
    try {
      await this.auth.login(this.returnUrl, 'login');
    } catch {
      this.error.set('Impossible d’ouvrir le service de connexion.');
    } finally {
      this.busy.set(false);
    }
  }
}
