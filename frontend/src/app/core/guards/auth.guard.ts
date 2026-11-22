import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { UserRole } from '../models/user.model';
import { AuthService, internalPath } from '../services/auth.service';

export const authGuard: CanActivateFn = async (_route, state) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  await auth.initialize();
  return auth.isAuthenticated() || router.createUrlTree(['/connexion'], { queryParams: { returnUrl: state.url } });
};

export const guestGuard: CanActivateFn = async (route) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  await auth.initialize();
  const path = internalPath(route.queryParamMap.get('returnUrl'));
  if (!auth.isAuthenticated()) {
    if (auth.currentUser() && path.startsWith('/invitation/')) return router.parseUrl(path);
    return true;
  }
  return router.parseUrl(/^\/(connexion|inscription|verification-2fa|mot-de-passe-oublie)([/?#]|$)/.test(path)
    ? '/tableau-de-bord' : path);
};

export const sessionGuard: CanActivateFn = async () => {
  await inject(AuthService).initialize();
  return true;
};

export const roleGuard: CanActivateFn = (route) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const roles = route.data['roles'] as UserRole[] | undefined;
  return !roles || auth.hasAnyRole(...roles) || router.createUrlTree(['/tableau-de-bord']);
};
