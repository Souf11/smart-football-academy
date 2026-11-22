import { Routes } from '@angular/router';
import { authGuard, guestGuard, roleGuard, sessionGuard } from './core/guards/auth.guard';
import { FEATURE_ROLES } from './core/app-access';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'tableau-de-bord' },
  {
    path: 'connexion',
    canActivate: [guestGuard],
    loadComponent: () => import('./modules/auth/login/login.component').then((m) => m.LoginComponent),
  },
  {
    path: 'inscription',
    canActivate: [guestGuard],
    loadComponent: () => import('./modules/auth/signup/signup.component').then((m) => m.SignupComponent),
  },
  {
    path: 'mot-de-passe-oublie',
    canActivate: [guestGuard],
    loadComponent: () =>
      import('./modules/auth/forgot-password/forgot-password.component').then((m) => m.ForgotPasswordComponent),
  },
  {
    path: 'verification-2fa',
    redirectTo: 'connexion',
  },
  {
    path: 'invitation/:academyId/:token',
    canActivate: [sessionGuard],
    loadComponent: () => import('./modules/auth/invitation/accept-invitation.component').then((m) => m.AcceptInvitationComponent),
  },
  {
    path: '',
    canActivate: [authGuard],
    canActivateChild: [roleGuard],
    loadComponent: () => import('./shared/layout/shell/shell.component').then((m) => m.ShellComponent),
    children: [
      {
        path: 'tableau-de-bord',
        loadComponent: () => import('./modules/dashboard/dashboard.component').then((m) => m.DashboardComponent),
      },
      {
        path: 'joueurs',
        data: { roles: FEATURE_ROLES.players },
        loadComponent: () => import('./modules/players/players-list.component').then((m) => m.PlayersListComponent),
      },
      {
        path: 'joueurs/:id',
        data: { roles: FEATURE_ROLES.players },
        loadComponent: () => import('./modules/players/player-profile.component').then((m) => m.PlayerProfileComponent),
      },
      {
        path: 'equipes',
        loadComponent: () => import('./modules/teams/teams-list.component').then((m) => m.TeamsListComponent),
      },
      {
        path: 'entrainements',
        loadComponent: () =>
          import('./modules/trainings/trainings.component').then((m) => m.TrainingsComponent),
      },
      {
        path: 'matchs',
        loadComponent: () => import('./modules/matches/matches.component').then((m) => m.MatchesComponent),
      },
      {
        path: 'paiements',
        data: { roles: FEATURE_ROLES.payments },
        loadComponent: () => import('./modules/payments/payments.component').then((m) => m.PaymentsComponent),
      },
      {
        path: 'communication',
        loadComponent: () =>
          import('./modules/communication/communication.component').then((m) => m.CommunicationComponent),
      },
      {
        path: 'analyse-video',
        data: { roles: FEATURE_ROLES.video },
        loadComponent: () =>
          import('./modules/video-analysis/video-analysis.component').then((m) => m.VideoAnalysisComponent),
      },
      {
        path: 'suivi-medical',
        data: { roles: FEATURE_ROLES.medical },
        loadComponent: () => import('./modules/medical/medical.component').then((m) => m.MedicalComponent),
      },
      {
        path: 'invitations',
        data: { roles: FEATURE_ROLES.invitations },
        loadComponent: () => import('./modules/auth/invitation/invitations.component').then((m) => m.InvitationsComponent),
      },
      {
        path: 'parametres',
        loadComponent: () => import('./modules/settings/settings.component').then((m) => m.SettingsComponent),
      },
    ],
  },
  { path: '**', redirectTo: 'tableau-de-bord' },
];
