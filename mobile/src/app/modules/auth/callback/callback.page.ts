import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { IonContent } from '@ionic/angular/standalone';
import { apiError } from '../../../core/api/api';
import { AuthService } from '../../../core/services/auth.service';

@Component({
  selector: 'sfa-auth-callback',
  standalone: true,
  imports: [IonContent, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ion-content>
      <main class="mx-auto max-w-sm px-5 py-10">
        <h1 class="font-display text-3xl font-bold">Connexion</h1>
        @if (error(); as message) {
          <p class="mt-3 text-red-700" role="alert">{{ message }}</p>
          <a routerLink="/connexion" class="btn-primary mt-5">Revenir à la connexion</a>
        } @else {
          <p class="mt-3" role="status">Vérification de votre session…</p>
        }
      </main>
    </ion-content>
  `,
})
export class CallbackPage {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  readonly error = signal<string | null>(null);

  constructor() {
    const params = new URLSearchParams(this.route.snapshot.queryParams as Record<string, string>);
    void this.auth.finish(params)
      .then((url) => this.router.navigateByUrl(url, { replaceUrl: true }))
      .catch((error) => this.error.set(apiError(error)));
  }
}
