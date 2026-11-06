import { Routes } from '@angular/router';
import { authGuard, guestGuard, twoFactorGuard } from './core/guards/auth.guard';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'tabs/accueil' },
  {
    path: 'connexion',
    canActivate: [guestGuard],
    loadComponent: () => import('./modules/auth/login/login.page').then((m) => m.LoginPage),
  },
  {
    path: 'inscription',
    canActivate: [guestGuard],
    loadComponent: () => import('./modules/auth/signup/signup.page').then((m) => m.SignupPage),
  },
  {
    path: 'mot-de-passe-oublie',
    canActivate: [guestGuard],
    loadComponent: () =>
      import('./modules/auth/forgot-password/forgot-password.page').then((m) => m.ForgotPasswordPage),
  },
  {
    path: 'verification-2fa',
    canActivate: [twoFactorGuard],
    loadComponent: () => import('./modules/auth/two-factor/two-factor.page').then((m) => m.TwoFactorPage),
  },
  {
    path: 'tabs',
    canActivate: [authGuard],
    loadComponent: () => import('./shared/layout/tabs/tabs.page').then((m) => m.TabsPage),
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'accueil' },
      {
        path: 'accueil',
        loadComponent: () => import('./modules/dashboard/dashboard.page').then((m) => m.DashboardPage),
      },
      {
        path: 'joueurs',
        loadComponent: () => import('./modules/players/players.page').then((m) => m.PlayersPage),
      },
      {
        path: 'entrainements',
        loadComponent: () => import('./modules/trainings/trainings.page').then((m) => m.TrainingsPage),
      },
      {
        path: 'matchs',
        loadComponent: () => import('./modules/matches/matches.page').then((m) => m.MatchesPage),
      },
      {
        path: 'plus',
        loadComponent: () => import('./modules/more/more.page').then((m) => m.MorePage),
      },
    ],
  },
  {
    path: 'equipes',
    canActivate: [authGuard],
    loadComponent: () => import('./modules/teams/teams.page').then((m) => m.TeamsPage),
  },
  {
    path: 'paiements',
    canActivate: [authGuard],
    loadComponent: () => import('./modules/payments/payments.page').then((m) => m.PaymentsPage),
  },
  {
    path: 'communication',
    canActivate: [authGuard],
    loadComponent: () => import('./modules/communication/communication.page').then((m) => m.CommunicationPage),
  },
  {
    path: 'analyse-video',
    canActivate: [authGuard],
    loadComponent: () => import('./modules/video-analysis/video-analysis.page').then((m) => m.VideoAnalysisPage),
  },
  {
    path: 'parametres',
    canActivate: [authGuard],
    loadComponent: () => import('./modules/settings/settings.page').then((m) => m.SettingsPage),
  },
  { path: '**', redirectTo: 'tabs/accueil' },
];
