import { HttpErrorResponse } from '@angular/common/http';

export function apiErrorMessage(error: unknown, fallback: string): string {
  if (!(error instanceof HttpErrorResponse)) return fallback;
  if (error.status === 0 || error.status >= 500) return 'Le service est indisponible. Réessayez dans un instant.';
  if (error.status === 401) return 'Votre session a expiré. Reconnectez-vous.';
  if (error.status === 403) return 'Vous n’avez pas accès à cette opération.';
  if (error.status === 404) return 'Cette ressource est introuvable.';
  if (typeof error.error?.detail === 'string' && error.error.detail) return error.error.detail;
  if (error.status === 409) return 'L’opération est en conflit avec les données actuelles. Actualisez la page et réessayez.';
  return fallback;
}
