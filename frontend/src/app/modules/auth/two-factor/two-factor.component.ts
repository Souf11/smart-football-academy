import { ChangeDetectionStrategy, Component, ElementRef, QueryList, ViewChildren, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Router } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { IconComponent } from '../../../shared/ui/icon/icon.component';
import { AuthCardShellComponent } from '../../../shared/ui/auth-card-shell/auth-card-shell.component';
import { AuthAlertComponent } from '../../../shared/ui/auth-alert/auth-alert.component';
import { SubmitButtonComponent } from '../../../shared/ui/submit-button/submit-button.component';

@Component({
  selector: 'sfa-two-factor',
  standalone: true,
  imports: [CommonModule, IconComponent, AuthCardShellComponent, AuthAlertComponent, SubmitButtonComponent],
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
        <rect x="2" y="30" width="16" height="40" fill="none" stroke="white" stroke-width="0.3" />
        <rect x="82" y="30" width="16" height="40" fill="none" stroke="white" stroke-width="0.3" />
      </svg>

      <div class="mb-5 flex h-12 w-12 items-center justify-center rounded-xl bg-pitch-50">
        <sfa-icon name="shield-check" [size]="24" class="text-pitch" />
      </div>
      <h1 class="font-display text-3xl font-extrabold uppercase leading-tight text-night-900">
        Vérification en deux étapes
      </h1>
      <p class="mt-3 text-sm text-night-900/60">
        Saisissez le code à 6 chiffres affiché dans votre application d'authentification.
      </p>

      <p class="mb-2 mt-7 text-sm font-semibold text-night-900">Code de vérification</p>
      <div class="flex gap-2.5">
        @for (i of indices; track i) {
          <input
            #digitInput
            type="text"
            inputmode="numeric"
            maxlength="1"
            class="h-14 w-full rounded-xl border border-night-900/15 text-center text-xl font-semibold text-night-900 outline-none focus:border-pitch focus:ring-2 focus:ring-pitch/20"
            [value]="digits()[i]"
            (input)="onDigit(i, $event)"
            (keydown)="onKeydown(i, $event)"
          />
        }
      </div>

      @if (errorMessage()) {
        <div class="mt-4">
          <sfa-auth-alert tone="error">{{ errorMessage() }}</sfa-auth-alert>
        </div>
      }

      <div class="mt-7">
        <sfa-submit-button
          type="button"
          label="Vérifier et continuer"
          loadingLabel="Vérification..."
          [loading]="loading()"
          [disabled]="!isComplete()"
          (click)="submit()"
        />
      </div>

      <div class="mt-5 flex items-center justify-between text-sm">
        <span class="text-night-900/50">Code perdu ?</span>
        <button type="button" (click)="useBackupCode()" class="font-semibold text-pitch">
          Utiliser un code de secours
        </button>
      </div>
    </sfa-auth-card-shell>
  `,
})
export class TwoFactorComponent {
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
        void this.router.navigate(['/tableau-de-bord']);
      },
      error: (err: Error) => {
        this.loading.set(false);
        this.errorMessage.set(err.message);
      },
    });
  }
}
