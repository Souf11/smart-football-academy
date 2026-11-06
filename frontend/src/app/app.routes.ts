import { Routes } from '@angular/router';
import { authGuard, guestGuard, twoFactorGuard } from './core/guards/auth.guard';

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
    canActivate: [twoFactorGuard],
    loadComponent: () =>
      import('./modules/auth/two-factor/two-factor.component').then((m) => m.TwoFactorComponent),
  },
  {
    path: '',
    canActivate: [authGuard],
    loadComponent: () => import('./shared/layout/shell/shell.component').then((m) => m.ShellComponent),
    children: [
      {
        path: 'tableau-de-bord',
        loadComponent: () => import('./modules/dashboard/dashboard.component').then((m) => m.DashboardComponent),
      },
      {
        path: 'joueurs',
        loadComponent: () => import('./modules/players/players-list.component').then((m) => m.PlayersListComponent),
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
        loadComponent: () => import('./modules/payments/payments.component').then((m) => m.PaymentsComponent),
      },
      {
        path: 'communication',
        loadComponent: () =>
          import('./modules/communication/communication.component').then((m) => m.CommunicationComponent),
      },
      {
        path: 'analyse-video',
        loadComponent: () =>
          import('./modules/video-analysis/video-analysis.component').then((m) => m.VideoAnalysisComponent),
      },
      {
        path: 'parametres',
        loadComponent: () => import('./modules/settings/settings.component').then((m) => m.SettingsComponent),
      },
    ],
  },
  { path: '**', redirectTo: 'tableau-de-bord' },
];
