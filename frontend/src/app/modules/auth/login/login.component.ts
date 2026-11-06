import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { IconComponent } from '../../../shared/ui/icon/icon.component';
import { LogoComponent } from '../../../shared/ui/logo/logo.component';
import { PitchPreviewComponent } from '../../../shared/ui/pitch-preview/pitch-preview.component';

type Channel = 'email' | 'phone';

@Component({
  selector: 'sfa-login',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, RouterLink, IconComponent, LogoComponent, PitchPreviewComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="flex min-h-screen flex-col bg-white lg:flex-row">
      <!-- Hero -->
      <div class="relative overflow-hidden bg-night-900 px-6 pb-16 pt-10 text-white lg:flex lg:w-1/2 lg:flex-col lg:justify-between lg:px-16 lg:py-14">
        <a routerLink="/connexion" class="flex items-center gap-3">
          <sfa-logo [size]="40" />
          <span class="font-display leading-none">
            <span class="block text-lg font-bold tracking-wide">SMART FOOTBALL</span>
            <span class="block text-xs font-semibold tracking-[0.2em] text-amber-600">ACADEMY</span>
          </span>
        </a>

        <div class="hidden lg:block">
          <sfa-pitch-preview />
        </div>

        <div class="hidden lg:block">
          <h2 class="font-display text-5xl font-extrabold uppercase leading-[0.95]">
            Du terrain<br />à la <span class="text-amber-600">donnée.</span>
          </h2>
          <p class="mt-5 max-w-sm text-white/70">
            Gérez joueurs, séances et paiements. Analysez chaque match grâce à l'analyse vidéo par IA.
          </p>
          <div class="mt-6 flex flex-wrap gap-3">
            @for (pill of pills; track pill) {
              <span class="rounded-full border border-white/25 px-4 py-2 text-sm text-white/90">{{ pill }}</span>
            }
          </div>
        </div>
      </div>

      <!-- Form -->
      <div class="relative -mt-8 flex-1 rounded-t-[32px] bg-white px-6 pb-12 pt-10 lg:mt-0 lg:flex lg:items-center lg:justify-center lg:rounded-none lg:px-16 lg:py-14">
        <a
          routerLink="/inscription"
          class="absolute right-10 top-10 hidden text-sm text-night-900/70 lg:block"
        >
          Pas encore de compte ? <span class="font-semibold text-pitch">Créer un compte</span>
        </a>

        <div class="mx-auto w-full max-w-md">
          <h1 class="font-display text-4xl font-extrabold uppercase text-night-900">Connexion</h1>
          <p class="mt-2 text-night-900/60 lg:hidden">Retrouvez votre équipe en un instant.</p>
          <p class="mt-2 hidden text-night-900/60 lg:block">Accédez à votre espace joueur, parent ou staff.</p>

          @if (signupSuccess()) {
            <div class="mt-5 flex items-center gap-2 rounded-xl bg-pitch-50 px-4 py-3 text-sm text-pitch-700">
              <sfa-icon name="check-circle" [size]="16" />
              Compte créé avec succès. Vous pouvez vous connecter.
            </div>
          }

          <form [formGroup]="form" (ngSubmit)="submit()" class="mt-7 flex flex-col gap-5">
            <div class="flex rounded-xl bg-mist p-1 text-sm font-semibold">
              <button
                type="button"
                (click)="setChannel('email')"
                class="flex-1 rounded-lg py-2.5 transition"
                [class]="channel() === 'email' ? 'bg-white text-night-900 shadow-sm' : 'text-night-900/50'"
              >
                E-mail
              </button>
              <button
                type="button"
                (click)="setChannel('phone')"
                class="flex-1 rounded-lg py-2.5 transition"
                [class]="channel() === 'phone' ? 'bg-white text-night-900 shadow-sm' : 'text-night-900/50'"
              >
                Téléphone
              </button>
            </div>

            <div>
              <label class="mb-1.5 block text-sm font-semibold text-night-900">
                {{ channel() === 'email' ? 'Adresse e-mail' : 'Téléphone' }}
              </label>
              <div class="relative">
                <sfa-icon
                  [name]="channel() === 'email' ? 'mail' : 'phone'"
                  [size]="17"
                  class="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-night-900/35"
                />
                <input
                  formControlName="identifier"
                  [type]="channel() === 'email' ? 'email' : 'tel'"
                  [placeholder]="channel() === 'email' ? 'prenom.nom@exemple.ma' : '+212 6 12 34 56 78'"
                  class="input-field pl-10"
                  autocomplete="username"
                />
              </div>
            </div>

            <div>
              <label class="mb-1.5 block text-sm font-semibold text-night-900">Mot de passe</label>
              <div class="relative">
                <sfa-icon name="lock" [size]="17" class="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-night-900/35" />
                <input
                  formControlName="password"
                  [type]="showPassword() ? 'text' : 'password'"
                  placeholder="Votre mot de passe"
                  class="input-field pl-10 pr-10"
                  autocomplete="current-password"
                />
                <button
                  type="button"
                  (click)="showPassword.set(!showPassword())"
                  class="absolute right-3.5 top-1/2 -translate-y-1/2 text-night-900/40 hover:text-night-900"
                >
                  <sfa-icon [name]="showPassword() ? 'eye-off' : 'eye'" [size]="17" />
                </button>
              </div>
            </div>

            <div class="flex items-center justify-between text-sm">
              <label class="flex items-center gap-2 text-night-900/70">
                <input type="checkbox" formControlName="rememberMe" class="h-4 w-4 rounded border-night-900/25 text-pitch focus:ring-pitch" />
                Rester connecté
              </label>
              <a routerLink="/mot-de-passe-oublie" class="font-semibold text-pitch">Mot de passe oublié ?</a>
            </div>

            @if (errorMessage()) {
              <div class="flex items-center gap-2 rounded-xl bg-rose-50 px-4 py-3 text-sm text-rose-600">
                <sfa-icon name="alert-circle" [size]="16" />
                {{ errorMessage() }}
              </div>
            }

            <button type="submit" class="btn-primary w-full" [disabled]="form.invalid || loading()">
              {{ loading() ? 'Connexion...' : 'Se connecter' }}
              @if (!loading()) {
                <sfa-icon name="arrow-right" [size]="16" />
              }
            </button>

            <div class="flex items-start gap-3 rounded-xl bg-mist p-4 text-sm text-night-900/70">
              <sfa-icon name="shield-check" [size]="18" class="mt-0.5 shrink-0 text-pitch" />
              <span>Staff et administrateurs : un code de vérification en deux étapes vous sera demandé après connexion.</span>
            </div>
          </form>

          <p class="mt-6 text-center text-sm text-night-900/60 lg:hidden">
            Pas encore de compte ? <a routerLink="/inscription" class="font-semibold text-pitch">Créer un compte</a>
          </p>

          <p class="mt-8 text-center text-xs text-night-900/40">
            Vos données sont protégées conformément à la loi 09-08 (CNDP).
          </p>
        </div>
      </div>
    </div>
  `,
})
export class LoginComponent {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  readonly pills = ["Gestion de l'académie", 'Analyse vidéo par IA', 'Espace parents'];

  readonly channel = signal<Channel>('email');
  readonly showPassword = signal(false);
  readonly loading = signal(false);
  readonly errorMessage = signal<string | null>(null);
  readonly signupSuccess = signal(this.route.snapshot.queryParamMap.get('inscription') === 'success');

  readonly form = this.fb.nonNullable.group({
    identifier: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required, Validators.minLength(6)]],
    rememberMe: [true],
  });

  setChannel(channel: Channel): void {
    this.channel.set(channel);
    const identifierControl = this.form.controls.identifier;
    identifierControl.setValue('');
    identifierControl.setValidators(
      channel === 'email' ? [Validators.required, Validators.email] : [Validators.required, Validators.minLength(8)]
    );
    identifierControl.updateValueAndValidity();
  }

  submit(): void {
    if (this.form.invalid || this.loading()) return;
    this.loading.set(true);
    this.errorMessage.set(null);

    const { identifier, password, rememberMe } = this.form.getRawValue();
    this.auth.login({ identifier, password, rememberMe, channel: this.channel() }).subscribe({
      next: ({ requiresTwoFactor }) => {
        this.loading.set(false);
        if (requiresTwoFactor) {
          this.router.navigate(['/verification-2fa']);
        } else {
          const returnUrl = this.route.snapshot.queryParamMap.get('returnUrl') ?? '/tableau-de-bord';
          this.router.navigateByUrl(returnUrl);
        }
      },
      error: (err: Error) => {
        this.loading.set(false);
        this.errorMessage.set(err.message);
      },
    });
  }
}
