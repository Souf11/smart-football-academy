import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { IonContent } from '@ionic/angular/standalone';
import { apiError } from '../../../core/api/api';
import { AuthService } from '../../../core/services/auth.service';
import { LogoComponent } from '../../../shared/ui/logo/logo.component';

@Component({
  selector: 'sfa-login',
  standalone: true,
  imports: [IonContent, LogoComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ion-content>
      <main class="mx-auto max-w-sm px-5 py-10">
        <sfa-logo />
        <h1 class="mt-6 font-display text-3xl font-bold">Connexion</h1>
        @if (auth.pending(); as user) {
          @if (user.requiresTwoFactor) {
            <p class="mt-3">Vérifiez votre identité pour accéder à votre compte.</p>
            <button type="button" class="btn-primary mt-5 w-full" [disabled]="busy()" (click)="start('mfa')">Vérifier mon identité</button>
          } @else {
            <p class="mt-3">Votre compte est en attente d’activation. Contactez votre académie pour obtenir un accès.</p>
            <button type="button" class="btn-secondary mt-5 w-full" (click)="auth.logout()">Se déconnecter</button>
          }
        } @else {
          <button type="button" class="btn-primary mt-5 w-full" [disabled]="busy()" (click)="start('login')">Se connecter</button>
          <div class="mt-4 flex flex-wrap justify-between gap-3 text-sm">
            <button type="button" class="font-semibold text-pitch" [disabled]="busy()" (click)="start('register')">Créer un compte</button>
            <button type="button" class="font-semibold text-pitch" [disabled]="busy()" (click)="start('reset')">Mot de passe oublié</button>
          </div>
        }
        @if (failure() || auth.error(); as error) {
          <p class="mt-4 text-sm text-red-700" role="alert">{{ error }}</p>
        }
      </main>
    </ion-content>
  `,
})
export class LoginPage {
  readonly auth = inject(AuthService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  readonly busy = signal(false);
  readonly failure = signal<string | null>(null);

  constructor() {
    void this.auth.restore().then((ready) => {
      if (ready) void this.router.navigateByUrl('/tabs/accueil', { replaceUrl: true });
    });
  }

  async start(mode: 'login' | 'register' | 'reset' | 'mfa'): Promise<void> {
    this.busy.set(true);
    this.failure.set(null);
    try {
      await this.auth.start(mode, this.route.snapshot.queryParamMap.get('returnUrl'));
    } catch (error) {
      this.failure.set(apiError(error));
    } finally {
      this.busy.set(false);
    }
  }
}
