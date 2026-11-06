import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { IconComponent } from '../../../shared/ui/icon/icon.component';
import { LogoComponent } from '../../../shared/ui/logo/logo.component';

@Component({
  selector: 'sfa-forgot-password',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, RouterLink, IconComponent, LogoComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="relative flex min-h-screen flex-col items-center justify-center overflow-hidden bg-night-900 px-6 py-16">
      <svg class="pointer-events-none absolute inset-0 h-full w-full opacity-[0.07]" viewBox="0 0 100 100" preserveAspectRatio="none">
        <line x1="50" y1="0" x2="50" y2="100" stroke="white" stroke-width="0.3" />
        <circle cx="50" cy="50" r="12" fill="none" stroke="white" stroke-width="0.3" />
      </svg>

      <a routerLink="/connexion" class="relative z-10 mb-10 flex items-center gap-3">
        <sfa-logo [size]="38" />
        <span class="font-display leading-none text-white">
          <span class="block text-base font-bold tracking-wide">SMART FOOTBALL</span>
          <span class="block text-[10px] font-semibold tracking-[0.2em] text-amber-600">ACADEMY</span>
        </span>
      </a>

      <div class="relative z-10 w-full max-w-md rounded-2xl bg-white p-8 shadow-2xl">
        @if (!submitted()) {
          <div class="mb-5 flex h-12 w-12 items-center justify-center rounded-xl bg-pitch-50">
            <sfa-icon name="key" [size]="22" class="text-pitch" />
          </div>
          <h1 class="font-display text-3xl font-extrabold uppercase leading-tight text-night-900">
            Mot de passe oublié
          </h1>
          <p class="mt-3 text-sm text-night-900/60">
            Indiquez l'adresse e-mail de votre compte. Nous vous envoyons un lien pour choisir un nouveau mot de
            passe.
          </p>

          <form [formGroup]="form" (ngSubmit)="submit()" class="mt-6 flex flex-col gap-5">
            <div>
              <label class="mb-1.5 block text-sm font-semibold text-night-900">Adresse e-mail</label>
              <div class="relative">
                <sfa-icon name="mail" [size]="17" class="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-night-900/35" />
                <input
                  formControlName="email"
                  type="email"
                  placeholder="prenom.nom@exemple.ma"
                  class="input-field pl-10"
                  autocomplete="email"
                />
              </div>
            </div>

            <button type="submit" class="btn-primary w-full" [disabled]="form.invalid || loading()">
              {{ loading() ? 'Envoi...' : 'Envoyer le lien' }}
              @if (!loading()) {
                <sfa-icon name="send" [size]="15" />
              }
            </button>
          </form>
        } @else {
          <div class="mb-5 flex h-12 w-12 items-center justify-center rounded-xl bg-pitch-50">
            <sfa-icon name="check-circle" [size]="22" class="text-pitch" />
          </div>
          <h1 class="font-display text-3xl font-extrabold uppercase leading-tight text-night-900">
            E-mail envoyé
          </h1>
          <p class="mt-3 text-sm text-night-900/60">
            Si un compte existe pour <strong>{{ form.value.email }}</strong>, un lien de réinitialisation vient de
            lui être envoyé.
          </p>
        }
      </div>

      <a routerLink="/connexion" class="relative z-10 mt-8 flex items-center gap-2 text-sm text-white/70 hover:text-white">
        <sfa-icon name="chevron-left" [size]="16" />
        Retour à la connexion
      </a>
    </div>
  `,
})
export class ForgotPasswordComponent {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthService);

  readonly loading = signal(false);
  readonly submitted = signal(false);

  readonly form = this.fb.nonNullable.group({
    email: ['', [Validators.required, Validators.email]],
  });

  submit(): void {
    if (this.form.invalid || this.loading()) return;
    this.loading.set(true);
    this.auth.requestPasswordReset(this.form.getRawValue().email).subscribe(() => {
      this.loading.set(false);
      this.submitted.set(true);
    });
  }
}
