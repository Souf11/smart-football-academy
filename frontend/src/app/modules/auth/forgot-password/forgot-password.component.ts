import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { AuthService } from '../../../core/services/auth.service';
import { IconComponent } from '../../../shared/ui/icon/icon.component';
import { AuthCardShellComponent } from '../../../shared/ui/auth-card-shell/auth-card-shell.component';
import { SubmitButtonComponent } from '../../../shared/ui/submit-button/submit-button.component';

@Component({
  selector: 'sfa-forgot-password',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, IconComponent, AuthCardShellComponent, SubmitButtonComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sfa-auth-card-shell>
      <svg
        decoration
        class="pointer-events-none absolute inset-0 h-full w-full opacity-[0.07]"
        viewBox="0 0 100 100"
        preserveAspectRatio="none"
      >
        <line x1="50" y1="0" x2="50" y2="100" stroke="white" stroke-width="0.3" />
        <circle cx="50" cy="50" r="12" fill="none" stroke="white" stroke-width="0.3" />
      </svg>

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

          <sfa-submit-button label="Envoyer le lien" loadingLabel="Envoi..." icon="send" [loading]="loading()" [disabled]="form.invalid" />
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
    </sfa-auth-card-shell>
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
