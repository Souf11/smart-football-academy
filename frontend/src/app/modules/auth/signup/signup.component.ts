import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { AuthCardShellComponent } from '../../../shared/ui/auth-card-shell/auth-card-shell.component';
import { AuthAlertComponent } from '../../../shared/ui/auth-alert/auth-alert.component';

@Component({
  selector: 'sfa-signup',
  standalone: true,
  imports: [AuthCardShellComponent, AuthAlertComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sfa-auth-card-shell [returnUrl]="returnUrl">
      <h1 class="font-display text-3xl font-bold text-night-900">Créer un compte</h1>
      <p class="mt-3 text-sm text-night-900/70">
        Utilisez l’adresse e-mail de votre invitation, puis confirmez votre adresse pour rejoindre l’académie.
      </p>
      <button type="button" class="btn-primary mt-5 w-full" [disabled]="busy()" (click)="register()">
        Continuer vers l’inscription
      </button>
      @if (error() || auth.error(); as message) {
        <div class="mt-4"><sfa-auth-alert tone="error">{{ message }}</sfa-auth-alert></div>
      }
    </sfa-auth-card-shell>
  `,
})
export class SignupComponent {
  readonly auth = inject(AuthService);
  readonly returnUrl = inject(ActivatedRoute).snapshot.queryParamMap.get('returnUrl');
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);

  async register(): Promise<void> {
    this.busy.set(true);
    this.error.set(null);
    try {
      await this.auth.register(this.returnUrl);
    } catch {
      this.error.set('Impossible d’ouvrir le service d’inscription.');
    } finally {
      this.busy.set(false);
    }
  }
}
