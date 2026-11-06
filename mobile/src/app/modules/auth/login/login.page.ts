import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { IonCheckbox, IonContent, IonIcon } from '@ionic/angular/standalone';
import { AuthService } from '../../../core/services/auth.service';
import { LogoComponent } from '../../../shared/ui/logo/logo.component';

type Channel = 'email' | 'phone';

@Component({
  selector: 'sfa-login',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, RouterLink, IonContent, IonIcon, IonCheckbox, LogoComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ion-content [fullscreen]="true" [scrollY]="true">
      <div class="flex min-h-full flex-col bg-white">
        <div class="flex flex-col items-center bg-night-900 px-6 pb-14 pt-10 text-white" style="padding-top: max(2.5rem, env(safe-area-inset-top))">
          <sfa-logo [size]="52" />
          <span class="mt-3 text-center font-display leading-none">
            <span class="block text-xl font-bold tracking-wide">SMART FOOTBALL</span>
            <span class="block text-xs font-semibold tracking-[0.25em] text-amber-600">ACADEMY</span>
          </span>
        </div>

        <div class="relative -mt-7 flex-1 rounded-t-[28px] bg-white px-6 pb-10 pt-8">
          <h1 class="font-display text-3xl font-extrabold uppercase text-night-900">Connexion</h1>
          <p class="mt-1.5 text-sm text-night-900/60">Retrouvez votre équipe en un instant.</p>

          @if (signupSuccess()) {
            <div class="mt-5 flex items-center gap-2 rounded-xl bg-pitch-50 px-4 py-3 text-sm text-pitch-700">
              <ion-icon name="checkmark-circle-outline" class="text-base" />
              Compte créé avec succès. Vous pouvez vous connecter.
            </div>
          }

          <form [formGroup]="form" (ngSubmit)="submit()" class="mt-6 flex flex-col gap-4">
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
                <ion-icon
                  [name]="channel() === 'email' ? 'mail-outline' : 'call-outline'"
                  class="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-base text-night-900/35"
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
                <ion-icon name="lock-closed-outline" class="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-base text-night-900/35" />
                <input
                  formControlName="password"
                  [type]="showPassword() ? 'text' : 'password'"
                  placeholder="Votre mot de passe"
                  class="input-field pl-10 pr-10"
                  autocomplete="current-password"
                />
                <button type="button" (click)="showPassword.set(!showPassword())" class="absolute right-3.5 top-1/2 -translate-y-1/2 text-night-900/40">
                  <ion-icon [name]="showPassword() ? 'eye-off-outline' : 'eye-outline'" class="text-base" />
                </button>
              </div>
            </div>

            <div class="flex items-center justify-between text-sm">
              <label class="flex items-center gap-2 text-night-900/70">
                <ion-checkbox formControlName="rememberMe" class="scale-90" color="success" />
                Rester connecté
              </label>
              <a routerLink="/mot-de-passe-oublie" class="font-semibold text-pitch">Mot de passe oublié ?</a>
            </div>

            @if (errorMessage()) {
              <div class="flex items-center gap-2 rounded-xl bg-rose-50 px-4 py-3 text-sm text-rose-600">
                <ion-icon name="alert-circle-outline" class="text-base" />
                {{ errorMessage() }}
              </div>
            }

            <button type="submit" class="btn-primary w-full" [disabled]="form.invalid || loading()">
              {{ loading() ? 'Connexion...' : 'Se connecter' }}
              @if (!loading()) {
                <ion-icon name="arrow-forward-outline" class="text-base" />
              }
            </button>

            <div class="flex items-start gap-3 rounded-xl bg-mist p-4 text-sm text-night-900/70">
              <ion-icon name="shield-checkmark-outline" class="mt-0.5 shrink-0 text-lg text-pitch" />
              <span>Staff et administrateurs : un code de vérification en deux étapes vous sera demandé après connexion.</span>
            </div>
          </form>

          <p class="mt-6 text-center text-sm text-night-900/60">
            Pas encore de compte ? <a routerLink="/inscription" class="font-semibold text-pitch">Créer un compte</a>
          </p>

          <p class="mt-8 text-center text-xs text-night-900/40">
            Vos données sont protégées conformément à la loi 09-08 (CNDP).
          </p>
        </div>
      </div>
    </ion-content>
  `,
})
export class LoginPage {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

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
          const returnUrl = this.route.snapshot.queryParamMap.get('returnUrl') ?? '/tabs/accueil';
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
