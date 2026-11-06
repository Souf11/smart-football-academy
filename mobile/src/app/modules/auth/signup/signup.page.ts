import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { AbstractControl, FormBuilder, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { IonCheckbox, IonContent, IonIcon } from '@ionic/angular/standalone';
import { AuthService } from '../../../core/services/auth.service';
import { LogoComponent } from '../../../shared/ui/logo/logo.component';

type Profile = 'parent' | 'player';

function passwordsMatch(control: AbstractControl): ValidationErrors | null {
  const password = control.get('password')?.value;
  const confirm = control.get('confirmPassword')?.value;
  return password && confirm && password !== confirm ? { mismatch: true } : null;
}

@Component({
  selector: 'sfa-signup',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, RouterLink, IonContent, IonIcon, IonCheckbox, LogoComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ion-content [fullscreen]="true" [scrollY]="true">
      <div class="flex min-h-full flex-col bg-white">
        <div class="flex items-center justify-between bg-night-900 px-6 pb-8 text-white" style="padding-top: max(2rem, env(safe-area-inset-top))">
          <a routerLink="/connexion" class="flex items-center gap-2.5">
            <sfa-logo [size]="36" />
            <span class="font-display leading-none">
              <span class="block text-base font-bold tracking-wide">SMART FOOTBALL</span>
              <span class="block text-[10px] font-semibold tracking-[0.2em] text-amber-600">ACADEMY</span>
            </span>
          </a>
        </div>

        <div class="relative -mt-5 flex-1 rounded-t-[28px] bg-white px-6 pb-10 pt-7">
          <h1 class="font-display text-3xl font-extrabold uppercase text-night-900">
            Créer un <span class="text-amber-600">compte</span>
          </h1>
          <p class="mt-1.5 text-sm text-night-900/60">Choisissez votre profil, puis renseignez vos informations.</p>

          <form [formGroup]="form" (ngSubmit)="submit()" class="mt-6 flex flex-col gap-4">
            <div class="grid grid-cols-2 gap-3">
              <button
                type="button"
                (click)="setProfile('parent')"
                class="rounded-xl border p-3.5 text-left transition"
                [class]="profile() === 'parent' ? 'border-pitch bg-pitch-50' : 'border-night-900/12'"
              >
                <div class="flex h-8 w-8 items-center justify-center rounded-lg" [class]="profile() === 'parent' ? 'bg-pitch text-white' : 'bg-night-900/5 text-night-900/50'">
                  <ion-icon name="people-outline" class="text-base" />
                </div>
                <p class="mt-2 text-sm font-semibold text-night-900">Parent</p>
                <p class="text-xs text-night-900/50">Suivre mon enfant</p>
              </button>
              <button
                type="button"
                (click)="setProfile('player')"
                class="rounded-xl border p-3.5 text-left transition"
                [class]="profile() === 'player' ? 'border-pitch bg-pitch-50' : 'border-night-900/12'"
              >
                <div class="flex h-8 w-8 items-center justify-center rounded-lg" [class]="profile() === 'player' ? 'bg-pitch text-white' : 'bg-night-900/5 text-night-900/50'">
                  <ion-icon name="football-outline" class="text-base" />
                </div>
                <p class="mt-2 text-sm font-semibold text-night-900">Joueur</p>
                <p class="text-xs text-night-900/50">Accéder à mon espace</p>
              </button>
            </div>

            <div class="grid grid-cols-2 gap-3">
              <div>
                <label class="mb-1.5 block text-sm font-semibold text-night-900">Prénom</label>
                <input formControlName="firstName" type="text" placeholder="Youssef" class="input-field" autocomplete="given-name" />
              </div>
              <div>
                <label class="mb-1.5 block text-sm font-semibold text-night-900">Nom</label>
                <input formControlName="lastName" type="text" placeholder="El Amrani" class="input-field" autocomplete="family-name" />
              </div>
            </div>

            <div>
              <label class="mb-1.5 block text-sm font-semibold text-night-900">Adresse e-mail</label>
              <div class="relative">
                <ion-icon name="mail-outline" class="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-base text-night-900/35" />
                <input formControlName="email" type="email" placeholder="prenom.nom@exemple.ma" class="input-field pl-10" autocomplete="email" />
              </div>
            </div>

            <div>
              <label class="mb-1.5 block text-sm font-semibold text-night-900">Téléphone</label>
              <div class="flex overflow-hidden rounded-xl border border-night-900/10 focus-within:border-pitch focus-within:ring-2 focus-within:ring-pitch/20">
                <span class="flex items-center bg-mist px-3.5 text-sm font-semibold text-night-900/60">+212</span>
                <input formControlName="phoneLocal" type="tel" placeholder="6 12 34 56 78" class="w-full border-0 px-3.5 py-3 text-sm outline-none" autocomplete="tel-national" />
              </div>
            </div>

            <div>
              <label class="mb-1.5 block text-sm font-semibold text-night-900">Mot de passe</label>
              <div class="relative">
                <ion-icon name="lock-closed-outline" class="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-base text-night-900/35" />
                <input
                  formControlName="password"
                  [type]="showPassword() ? 'text' : 'password'"
                  placeholder="Au moins 8 caractères"
                  class="input-field pl-10 pr-10"
                  autocomplete="new-password"
                />
                <button type="button" (click)="showPassword.set(!showPassword())" class="absolute right-3.5 top-1/2 -translate-y-1/2 text-night-900/40">
                  <ion-icon [name]="showPassword() ? 'eye-off-outline' : 'eye-outline'" class="text-base" />
                </button>
              </div>
              <div class="mt-2 flex gap-1.5">
                @for (segment of [0, 1, 2, 3]; track segment) {
                  <span class="h-1.5 flex-1 rounded-full" [class]="segment < passwordStrength() ? strengthColor() : 'bg-night-900/10'"></span>
                }
              </div>
              <p class="mt-1.5 text-xs text-night-900/45">
                Utilisez une majuscule, un chiffre et un symbole pour un mot de passe solide.
              </p>
            </div>

            <div>
              <label class="mb-1.5 block text-sm font-semibold text-night-900">Confirmer le mot de passe</label>
              <input
                formControlName="confirmPassword"
                [type]="showPassword() ? 'text' : 'password'"
                placeholder="Retapez le mot de passe"
                class="input-field"
                autocomplete="new-password"
              />
              @if (form.errors?.['mismatch'] && form.controls.confirmPassword.touched) {
                <p class="mt-1.5 text-xs font-medium text-rose-600">Les mots de passe ne correspondent pas.</p>
              }
            </div>

            <label class="flex items-start gap-2.5 text-sm text-night-900/70">
              <ion-checkbox formControlName="acceptTerms" class="mt-0.5 scale-90" color="success" />
              J'accepte les conditions d'utilisation et le traitement de mes données personnelles conformément à la
              loi 09-08 (CNDP).
            </label>

            @if (errorMessage()) {
              <div class="flex items-center gap-2 rounded-xl bg-rose-50 px-4 py-3 text-sm text-rose-600">
                <ion-icon name="alert-circle-outline" class="text-base" />
                {{ errorMessage() }}
              </div>
            }

            <button type="submit" class="btn-primary w-full" [disabled]="form.invalid || loading()">
              {{ loading() ? 'Création...' : 'Créer mon compte' }}
              @if (!loading()) {
                <ion-icon name="arrow-forward-outline" class="text-base" />
              }
            </button>
          </form>

          <p class="mt-6 text-center text-sm text-night-900/60">
            Déjà un compte ? <a routerLink="/connexion" class="font-semibold text-pitch">Se connecter</a>
          </p>

          <p class="mt-6 text-center text-xs text-night-900/45">
            Coach ou membre du staff ? Votre compte est créé par l'administrateur de l'académie.
          </p>
        </div>
      </div>
    </ion-content>
  `,
})
export class SignupPage {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  readonly profile = signal<Profile>('parent');
  readonly showPassword = signal(false);
  readonly loading = signal(false);
  readonly errorMessage = signal<string | null>(null);

  readonly form = this.fb.nonNullable.group(
    {
      firstName: ['', Validators.required],
      lastName: ['', Validators.required],
      email: ['', [Validators.required, Validators.email]],
      phoneLocal: ['', [Validators.required, Validators.minLength(9)]],
      password: ['', [Validators.required, Validators.minLength(8)]],
      confirmPassword: ['', Validators.required],
      acceptTerms: [false, Validators.requiredTrue],
    },
    { validators: passwordsMatch }
  );

  readonly passwordStrength = computed(() => {
    const value = this.form.controls.password.value ?? '';
    let score = 0;
    if (value.length >= 8) score++;
    if (/[A-Z]/.test(value)) score++;
    if (/\d/.test(value)) score++;
    if (/[^A-Za-z0-9]/.test(value)) score++;
    return score;
  });

  readonly strengthColor = computed(() => {
    const score = this.passwordStrength();
    if (score <= 1) return 'bg-rose-500';
    if (score === 2) return 'bg-amber-600';
    return 'bg-pitch';
  });

  setProfile(profile: Profile): void {
    this.profile.set(profile);
  }

  submit(): void {
    if (this.form.invalid || this.loading()) return;
    this.loading.set(true);
    this.errorMessage.set(null);

    const raw = this.form.getRawValue();
    this.auth
      .signup({
        profile: this.profile(),
        firstName: raw.firstName,
        lastName: raw.lastName,
        email: raw.email,
        phone: `+212${raw.phoneLocal.replace(/\s+/g, '')}`,
        password: raw.password,
      })
      .subscribe({
        next: () => {
          this.loading.set(false);
          this.router.navigate(['/connexion'], { queryParams: { inscription: 'success' } });
        },
        error: (err: Error) => {
          this.loading.set(false);
          this.errorMessage.set(err.message);
        },
      });
  }
}
