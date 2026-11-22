import { Routes } from '@angular/router';
import { authGuard } from './core/guards/auth.guard';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'tabs/accueil' },
  {
    path: 'connexion/retour',
    loadComponent: () => import('./modules/auth/callback/callback.page').then((m) => m.CallbackPage),
  },
  {
    path: 'connexion',
    loadComponent: () => import('./modules/auth/login/login.page').then((m) => m.LoginPage),
  },
  { path: 'inscription', redirectTo: 'connexion', pathMatch: 'full' },
  { path: 'mot-de-passe-oublie', redirectTo: 'connexion', pathMatch: 'full' },
  { path: 'verification-2fa', redirectTo: 'connexion', pathMatch: 'full' },
  {
    path: 'tabs',
    canActivate: [authGuard],
    canActivateChild: [authGuard],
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
