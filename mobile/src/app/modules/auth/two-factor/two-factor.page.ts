import { ChangeDetectionStrategy, Component, ElementRef, QueryList, ViewChildren, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink, Router } from '@angular/router';
import { IonContent, IonIcon } from '@ionic/angular/standalone';
import { AuthService } from '../../../core/services/auth.service';
import { LogoComponent } from '../../../shared/ui/logo/logo.component';

@Component({
  selector: 'sfa-two-factor',
  standalone: true,
  imports: [CommonModule, RouterLink, IonContent, IonIcon, LogoComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ion-content [fullscreen]="true">
      <div class="flex min-h-full flex-col items-center justify-center bg-night-900 px-6 py-14" style="padding-top: max(3.5rem, env(safe-area-inset-top))">
        <a routerLink="/connexion" class="mb-8 flex items-center gap-3">
          <sfa-logo [size]="38" />
          <span class="font-display leading-none text-white">
            <span class="block text-base font-bold tracking-wide">SMART FOOTBALL</span>
            <span class="block text-[10px] font-semibold tracking-[0.2em] text-amber-600">ACADEMY</span>
          </span>
        </a>

        <div class="w-full max-w-md rounded-2xl bg-white p-7 shadow-2xl">
          <div class="mb-5 flex h-12 w-12 items-center justify-center rounded-xl bg-pitch-50">
            <ion-icon name="shield-checkmark-outline" class="text-xl text-pitch" />
          </div>
          <h1 class="font-display text-2xl font-extrabold uppercase leading-tight text-night-900">
            Vérification en deux étapes
          </h1>
          <p class="mt-3 text-sm text-night-900/60">
            Saisissez le code à 6 chiffres affiché dans votre application d'authentification.
          </p>

          <p class="mb-2 mt-6 text-sm font-semibold text-night-900">Code de vérification</p>
          <div class="flex gap-2">
            @for (i of indices; track i) {
              <input
                #digitInput
                type="text"
                inputmode="numeric"
                maxlength="1"
                class="h-14 w-full rounded-xl border border-night-900/15 py-3 text-center text-lg font-semibold text-night-900 outline-none focus:border-pitch focus:ring-2 focus:ring-pitch/20"
                [value]="digits()[i]"
                (input)="onDigit(i, $event)"
                (keydown)="onKeydown(i, $event)"
              />
            }
          </div>

          @if (errorMessage()) {
            <div class="mt-4 flex items-center gap-2 rounded-xl bg-rose-50 px-4 py-3 text-sm text-rose-600">
              <ion-icon name="alert-circle-outline" class="text-base" />
              {{ errorMessage() }}
            </div>
          }

          <button type="button" (click)="submit()" class="btn-primary mt-6 w-full" [disabled]="!isComplete() || loading()">
            {{ loading() ? 'Vérification...' : 'Vérifier et continuer' }}
            @if (!loading()) {
              <ion-icon name="arrow-forward-outline" class="text-base" />
            }
          </button>

          <div class="mt-5 flex items-center justify-between text-sm">
            <span class="text-night-900/50">Code perdu ?</span>
            <button type="button" (click)="useBackupCode()" class="font-semibold text-pitch">Utiliser un code de secours</button>
          </div>
        </div>

        <a routerLink="/connexion" class="mt-8 flex items-center gap-2 text-sm text-white/70">
          <ion-icon name="chevron-back-outline" class="text-base" />
          Retour à la connexion
        </a>
      </div>
    </ion-content>
  `,
})
export class TwoFactorPage {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  @ViewChildren('digitInput') digitInputs!: QueryList<ElementRef<HTMLInputElement>>;

  readonly indices = [0, 1, 2, 3, 4, 5];
  readonly digits = signal<string[]>(['', '', '', '', '', '']);
  readonly loading = signal(false);
  readonly errorMessage = signal<string | null>(null);

  readonly isComplete = () => this.digits().every((d) => d !== '');

  onDigit(index: number, event: Event): void {
    const input = event.target as HTMLInputElement;
    const value = input.value.replace(/\D/g, '').slice(-1);
    input.value = value;
    this.digits.update((d) => {
      const next = [...d];
      next[index] = value;
      return next;
    });
    if (value && index < 5) {
      this.digitInputs.get(index + 1)?.nativeElement.focus();
    }
  }

  onKeydown(index: number, event: KeyboardEvent): void {
    if (event.key === 'Backspace' && !this.digits()[index] && index > 0) {
      this.digitInputs.get(index - 1)?.nativeElement.focus();
    }
  }

  useBackupCode(): void {
    this.errorMessage.set('Les codes de secours ne sont pas disponibles dans cette démo.');
  }

  submit(): void {
    if (!this.isComplete() || this.loading()) return;
    this.loading.set(true);
    this.errorMessage.set(null);

    this.auth.verifyTwoFactor(this.digits().join('')).subscribe({
      next: () => {
        this.loading.set(false);
        this.router.navigate(['/tabs/accueil']);
      },
      error: (err: Error) => {
        this.loading.set(false);
        this.errorMessage.set(err.message);
      },
    });
  }
}
