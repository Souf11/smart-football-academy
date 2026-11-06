import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { SettingsService } from '../../core/services/settings.service';
import { NotificationSettings } from '../../core/models/settings.model';
import { PageHeaderComponent } from '../../shared/ui/page-header/page-header.component';
import { IconComponent } from '../../shared/ui/icon/icon.component';
import { ToggleSwitchComponent } from '../../shared/ui/toggle-switch/toggle-switch.component';
import { StatusPillComponent } from '../../shared/ui/status-pill/status-pill.component';

type SectionId = 'profil' | 'securite' | 'notifications' | 'academie' | 'confidentialite';

const SECTIONS: { id: SectionId; label: string }[] = [
  { id: 'profil', label: 'Profil' },
  { id: 'securite', label: 'Sécurité' },
  { id: 'notifications', label: 'Notifications' },
  { id: 'academie', label: 'Académie et staff' },
  { id: 'confidentialite', label: 'Confidentialité' },
];

const NOTIFICATION_ROWS: { key: keyof NotificationSettings; label: string; description: string }[] = [
  { key: 'push', label: 'Notifications push', description: 'Convocations, présences, annonces.' },
  { key: 'email', label: 'E-mail', description: "Rapports d'analyse et reçus de paiement." },
  { key: 'sms', label: 'SMS', description: 'Rappels de cotisation et alertes d’absence.' },
  { key: 'whatsapp', label: 'WhatsApp', description: "Annonces d'équipe." },
];

@Component({
  selector: 'sfa-settings',
  standalone: true,
  imports: [CommonModule, FormsModule, PageHeaderComponent, IconComponent, ToggleSwitchComponent, StatusPillComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sfa-page-header eyebrow="Compte, sécurité et académie" title="Paramètres" />

    <div class="grid grid-cols-1 gap-6 lg:grid-cols-[220px_1fr]">
      <nav class="flex gap-2 overflow-x-auto lg:flex-col lg:overflow-visible">
        @for (section of sections; track section.id) {
          <button
            type="button"
            (click)="goTo(section.id)"
            class="whitespace-nowrap rounded-xl px-4 py-2.5 text-left text-sm font-semibold transition"
            [class]="active() === section.id ? 'bg-pitch-50 text-pitch' : 'text-night-900/55 hover:bg-night-900/5'"
          >
            {{ section.label }}
          </button>
        }
      </nav>

      <div class="flex flex-col gap-6">
        <section id="sec-profil" class="card">
          <h2 class="mb-5 font-display text-xl font-bold uppercase tracking-wide text-night-900">Profil</h2>
          <div class="grid grid-cols-1 gap-4 sm:grid-cols-3">
            <div>
              <label class="mb-1.5 block text-sm font-semibold text-night-900">Prénom</label>
              <input type="text" class="input-field" [(ngModel)]="profileForm.firstName" />
            </div>
            <div>
              <label class="mb-1.5 block text-sm font-semibold text-night-900">Nom</label>
              <input type="text" class="input-field" [(ngModel)]="profileForm.lastName" />
            </div>
            <div>
              <label class="mb-1.5 block text-sm font-semibold text-night-900">Adresse e-mail</label>
              <input type="email" class="input-field" [(ngModel)]="profileForm.email" />
            </div>
          </div>
          <div class="mt-4 grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <label class="mb-1.5 block text-sm font-semibold text-night-900">Téléphone</label>
              <input type="tel" class="input-field" [(ngModel)]="profileForm.phone" />
            </div>
            <div>
              <label class="mb-1.5 block text-sm font-semibold text-night-900">Langue</label>
              <select class="input-field" [(ngModel)]="profileForm.language">
                <option>Français</option>
                <option>Arabe</option>
                <option>Anglais</option>
              </select>
            </div>
          </div>
          <div class="mt-5 flex items-center gap-3">
            <button type="button" class="btn-primary" (click)="saveProfile()">{{ saving() ? 'Enregistrement...' : 'Enregistrer' }}</button>
            @if (saved()) {
              <span class="flex items-center gap-1.5 text-sm font-medium text-pitch">
                <sfa-icon name="check" [size]="14" />
                Profil mis à jour
              </span>
            }
          </div>
        </section>

        <section id="sec-securite" class="card">
          <h2 class="mb-5 font-display text-xl font-bold uppercase tracking-wide text-night-900">Sécurité</h2>
          <div class="flex flex-col divide-y divide-night-900/6">
            <div class="flex items-center justify-between gap-4 py-4 first:pt-0">
              <div>
                <p class="font-semibold text-night-900">Vérification en deux étapes</p>
                <p class="text-sm text-night-900/50">Obligatoire pour le staff et les administrateurs.</p>
              </div>
              <sfa-toggle-switch [checked]="settings.security().twoFactorEnabled" (toggle)="settings.toggleTwoFactor()" />
            </div>
            <div class="flex items-center justify-between gap-4 py-4">
              <div>
                <p class="font-semibold text-night-900">Mot de passe</p>
                <p class="text-sm text-night-900/50">Dernière modification {{ settings.security().passwordUpdatedLabel }}.</p>
              </div>
              <button type="button" class="btn-secondary px-4 py-2">Modifier</button>
            </div>
            <div class="flex items-center justify-between gap-4 py-4 last:pb-0">
              <div>
                <p class="font-semibold text-night-900">Appareils connectés</p>
                <p class="text-sm text-night-900/50">
                  @for (d of settings.security().devices; track d.id; let last = $last) {
                    {{ d.label }} · {{ d.location }}{{ d.current ? ' · actif maintenant' : '' }}{{ last ? '' : ', ' }}
                  }
                </p>
              </div>
              <button type="button" class="btn-secondary px-4 py-2" (click)="settings.disconnectOtherDevices()">Déconnecter les autres</button>
            </div>
          </div>
        </section>

        <section id="sec-notifications" class="card">
          <h2 class="mb-5 font-display text-xl font-bold uppercase tracking-wide text-night-900">Notifications</h2>
          <div class="flex flex-col divide-y divide-night-900/6">
            @for (row of notificationRows; track row.key) {
              <div class="flex items-center justify-between gap-4 py-4 first:pt-0 last:pb-0">
                <div>
                  <p class="font-semibold text-night-900">{{ row.label }}</p>
                  <p class="text-sm text-night-900/50">{{ row.description }}</p>
                </div>
                <sfa-toggle-switch [checked]="settings.notifications()[row.key]" (toggle)="settings.toggleNotification(row.key)" />
              </div>
            }
          </div>
        </section>

        <section id="sec-academie" class="card">
          <div class="mb-5 flex items-center justify-between">
            <h2 class="font-display text-xl font-bold uppercase tracking-wide text-night-900">Académie et staff</h2>
            <button type="button" class="btn-secondary px-4 py-2">Inviter un membre</button>
          </div>
          <div class="overflow-x-auto">
            <table class="w-full min-w-[520px] border-collapse text-sm">
              <thead>
                <tr class="text-left text-xs font-semibold uppercase tracking-wide text-night-900/45">
                  <th class="pb-3">Nom</th>
                  <th class="pb-3">Rôle</th>
                  <th class="pb-3">Équipes</th>
                  <th class="pb-3">2FA</th>
                </tr>
              </thead>
              <tbody class="divide-y divide-night-900/6">
                @for (member of settings.staff(); track member.id) {
                  <tr>
                    <td class="py-3 font-semibold text-night-900">{{ member.name }}</td>
                    <td class="text-night-900/75">{{ member.role }}</td>
                    <td class="text-night-900/75">{{ member.teams }}</td>
                    <td><sfa-status-pill [label]="member.twoFactorEnabled ? 'Activée' : 'Désactivée'" [tone]="member.twoFactorEnabled ? 'success' : 'neutral'" /></td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
          <div class="mt-4 flex items-center justify-between">
            <p class="text-sm text-night-900/55">Saison active : <strong class="text-night-900">{{ settings.activeSeason() }}</strong></p>
            <button type="button" class="btn-secondary px-4 py-2">Gérer les saisons</button>
          </div>
        </section>

        <section id="sec-confidentialite" class="card">
          <h2 class="mb-4 font-display text-xl font-bold uppercase tracking-wide text-night-900">Confidentialité</h2>
          <p class="text-sm text-night-900/60">
            Les données des joueurs sont traitées conformément à la loi 09-08 (CNDP). Le suivi médical est restreint
            aux personnes autorisées et isolé du reste des données.
          </p>
          <div class="mt-4 flex flex-col divide-y divide-night-900/6">
            <div class="flex items-center justify-between gap-4 py-3.5">
              <div>
                <p class="font-semibold text-night-900">Consentements parentaux</p>
                <p class="text-sm text-night-900/50">Consulter et relancer les consentements en attente.</p>
              </div>
              <a href="javascript:void(0)" class="text-sm font-semibold text-pitch">Voir</a>
            </div>
            <div class="flex items-center justify-between gap-4 py-3.5">
              <div>
                <p class="font-semibold text-night-900">Exporter mes données</p>
                <p class="text-sm text-night-900/50">Télécharger une copie de vos informations.</p>
              </div>
              <button type="button" class="btn-secondary px-4 py-2">Exporter</button>
            </div>
          </div>
        </section>
      </div>
    </div>
  `,
})
export class SettingsComponent {
  readonly settings = inject(SettingsService);
  readonly sections = SECTIONS;
  readonly notificationRows = NOTIFICATION_ROWS;

  readonly active = signal<SectionId>('profil');
  readonly saving = signal(false);
  readonly saved = signal(false);

  profileForm = { ...this.settings.profile() };

  goTo(id: SectionId): void {
    this.active.set(id);
    document.getElementById(`sec-${id}`)?.scrollIntoView({ behavior: 'smooth', block: 'start' });
  }

  saveProfile(): void {
    this.saving.set(true);
    this.saved.set(false);
    this.settings.saveProfile(this.profileForm).subscribe(() => {
      this.saving.set(false);
      this.saved.set(true);
    });
  }
}
