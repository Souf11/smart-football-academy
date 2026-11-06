import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import {
  IonBackButton,
  IonButtons,
  IonContent,
  IonHeader,
  IonIcon,
  IonTitle,
  IonToggle,
  IonToolbar,
} from '@ionic/angular/standalone';
import { SettingsService } from '../../core/services/settings.service';
import { NotificationSettings } from '../../core/models/settings.model';

const NOTIFICATION_ROWS: { key: keyof NotificationSettings; label: string; description: string }[] = [
  { key: 'push', label: 'Notifications push', description: 'Convocations, présences, annonces.' },
  { key: 'email', label: 'E-mail', description: "Rapports d'analyse et reçus de paiement." },
  { key: 'sms', label: 'SMS', description: 'Rappels de cotisation et alertes d’absence.' },
  { key: 'whatsapp', label: 'WhatsApp', description: "Annonces d'équipe." },
];

@Component({
  selector: 'sfa-settings',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    IonHeader,
    IonToolbar,
    IonTitle,
    IonButtons,
    IonBackButton,
    IonContent,
    IonIcon,
    IonToggle,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ion-header class="ion-no-border">
      <ion-toolbar color="light">
        <ion-buttons slot="start">
          <ion-back-button defaultHref="/tabs/plus" text=""></ion-back-button>
        </ion-buttons>
        <ion-title class="font-display text-xl font-bold uppercase">Paramètres</ion-title>
      </ion-toolbar>
    </ion-header>

    <ion-content [fullscreen]="true">
      <div class="flex flex-col gap-4 px-4 py-4">
        <div class="card">
          <h2 class="mb-3 font-display text-lg font-bold uppercase tracking-wide text-night-900">Profil</h2>
          <div class="flex flex-col gap-3">
            <div class="grid grid-cols-2 gap-3">
              <div>
                <label class="mb-1.5 block text-sm font-semibold text-night-900">Prénom</label>
                <input type="text" class="input-field" [(ngModel)]="profileForm.firstName" />
              </div>
              <div>
                <label class="mb-1.5 block text-sm font-semibold text-night-900">Nom</label>
                <input type="text" class="input-field" [(ngModel)]="profileForm.lastName" />
              </div>
            </div>
            <div>
              <label class="mb-1.5 block text-sm font-semibold text-night-900">Adresse e-mail</label>
              <input type="email" class="input-field" [(ngModel)]="profileForm.email" />
            </div>
            <div>
              <label class="mb-1.5 block text-sm font-semibold text-night-900">Téléphone</label>
              <input type="tel" class="input-field" [(ngModel)]="profileForm.phone" />
            </div>
          </div>
          <div class="mt-4 flex items-center gap-3">
            <button type="button" class="btn-primary" (click)="saveProfile()">{{ saving() ? 'Enregistrement...' : 'Enregistrer' }}</button>
            @if (saved()) {
              <span class="flex items-center gap-1 text-sm font-medium text-pitch">
                <ion-icon name="checkmark-outline" class="text-sm" />
                Mis à jour
              </span>
            }
          </div>
        </div>

        <div class="card">
          <h2 class="mb-1 font-display text-lg font-bold uppercase tracking-wide text-night-900">Sécurité</h2>
          <div class="flex flex-col divide-y divide-night-900/6">
            <div class="flex items-center justify-between gap-3 py-3">
              <div class="min-w-0">
                <p class="font-semibold text-night-900">Vérification en deux étapes</p>
                <p class="text-xs text-night-900/50">Obligatoire pour le staff.</p>
              </div>
              <ion-toggle [checked]="settings.security().twoFactorEnabled" (ionChange)="settings.toggleTwoFactor()" color="success" class="shrink-0" />
            </div>
            <div class="flex items-center justify-between gap-3 py-3">
              <div class="min-w-0">
                <p class="font-semibold text-night-900">Mot de passe</p>
                <p class="text-xs text-night-900/50">Modifié {{ settings.security().passwordUpdatedLabel }}.</p>
              </div>
              <button type="button" class="btn-secondary shrink-0 px-3 py-1.5 text-xs">Modifier</button>
            </div>
          </div>
        </div>

        <div class="card">
          <h2 class="mb-1 font-display text-lg font-bold uppercase tracking-wide text-night-900">Notifications</h2>
          <div class="flex flex-col divide-y divide-night-900/6">
            @for (row of notificationRows; track row.key) {
              <div class="flex items-center justify-between gap-3 py-3">
                <div class="min-w-0">
                  <p class="font-semibold text-night-900">{{ row.label }}</p>
                  <p class="text-xs text-night-900/50">{{ row.description }}</p>
                </div>
                <ion-toggle [checked]="settings.notifications()[row.key]" (ionChange)="settings.toggleNotification(row.key)" color="success" class="shrink-0" />
              </div>
            }
          </div>
        </div>

        <div class="card">
          <h2 class="mb-1 font-display text-lg font-bold uppercase tracking-wide text-night-900">Académie et staff</h2>
          <div class="flex flex-col divide-y divide-night-900/6">
            @for (member of settings.staff(); track member.id) {
              <div class="flex items-center justify-between gap-3 py-2.5">
                <div class="min-w-0">
                  <p class="truncate font-semibold text-night-900">{{ member.name }}</p>
                  <p class="text-xs text-night-900/50">{{ member.role }} · {{ member.teams }}</p>
                </div>
                <span class="shrink-0 pill bg-pitch-50 text-pitch-700">2FA</span>
              </div>
            }
          </div>
          <p class="mt-3 text-sm text-night-900/55">Saison active : <strong class="text-night-900">{{ settings.activeSeason() }}</strong></p>
        </div>

        <div class="card mb-6">
          <h2 class="mb-2 font-display text-lg font-bold uppercase tracking-wide text-night-900">Confidentialité</h2>
          <p class="text-sm text-night-900/60">
            Les données des joueurs sont traitées conformément à la loi 09-08 (CNDP).
          </p>
          <button type="button" class="btn-secondary mt-3 w-full">Exporter mes données</button>
        </div>
      </div>
    </ion-content>
  `,
})
export class SettingsPage {
  readonly settings = inject(SettingsService);
  readonly notificationRows = NOTIFICATION_ROWS;

  readonly saving = signal(false);
  readonly saved = signal(false);

  profileForm = { ...this.settings.profile() };

  saveProfile(): void {
    this.saving.set(true);
    this.saved.set(false);
    this.settings.saveProfile(this.profileForm).subscribe(() => {
      this.saving.set(false);
      this.saved.set(true);
    });
  }
}
