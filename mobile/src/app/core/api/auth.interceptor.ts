import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, from, switchMap, throwError } from 'rxjs';
import { AuthService } from '../services/auth.service';
import { API_BASE } from './api';

export const authInterceptor: HttpInterceptorFn = (request, next) => {
  if (!request.url.startsWith(API_BASE + '/')) return next(request);
  const auth = inject(AuthService);
  const send = (token: string | null) => next(token ? request.clone({
    setHeaders: { Authorization: `Bearer ${token}` },
  }) : request);

  return from(auth.accessToken()).pipe(switchMap((token) => send(token).pipe(
    catchError((error: unknown) => {
      if (!(error instanceof HttpErrorResponse) || error.status !== 401 || !token) return throwError(() => error);
      return from(auth.accessToken(token)).pipe(switchMap((refreshed) => refreshed ? send(refreshed) : throwError(() => error)));
    }),
  )));
};
