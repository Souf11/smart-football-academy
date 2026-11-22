import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, expand, reduce } from 'rxjs';

export const API_BASE = (
  document.querySelector<HTMLMetaElement>('meta[name="sfa-api-base"]')?.content.trim() || '/api/v1'
).replace(/\/$/, '');

export function apiUrl(path: string): string {
  return API_BASE + path;
}

interface Page<T> {
  content: T[];
  totalPages?: number;
  page?: { totalPages: number };
  last?: boolean;
}

type Params = Record<string, string | number | boolean>;

@Injectable({ providedIn: 'root' })
export class Api {
  private readonly http = inject(HttpClient);

  get<T>(path: string, params?: Params): Observable<T> {
    return this.http.get<T>(apiUrl(path), { params });
  }

  list<T>(path: string, params: Params = {}): Observable<T[]> {
    const fetchPage = (index: number) => this.get<Page<T>>(path, { ...params, page: index, size: 100 });
    return fetchPage(0).pipe(
      expand((page, index) => {
        const total = page.page?.totalPages ?? page.totalPages;
        if (page.last === true || page.content.length === 0 || (total !== undefined && index + 1 >= total)) return [];
        return fetchPage(index + 1);
      }),
      reduce((items, page) => items.concat(page.content), [] as T[]),
    );
  }

  post<T>(path: string, body: unknown = null, headers?: Record<string, string>): Observable<T> {
    return this.http.post<T>(apiUrl(path), body, { headers });
  }

  put<T>(path: string, body: unknown = null): Observable<T> {
    return this.http.put<T>(apiUrl(path), body);
  }

  download(path: string): Observable<Blob> {
    return this.http.get(apiUrl(path), { responseType: 'blob' });
  }
}

export function apiError(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    if (error.status === 0) return 'Connexion au serveur impossible. Réessayez.';
    if (error.status === 401) return 'Votre session a expiré. Reconnectez-vous.';
    if (error.status === 403) return 'Vous n’avez pas accès à cette opération.';
    if (error.status === 409) return 'Les données ont changé sur le serveur. Actualisez et réessayez.';
    const detail = error.error?.detail ?? error.error?.message;
    if (error.status < 500 && typeof detail === 'string') return detail;
    if (error.status >= 500) return 'Cette opération est temporairement indisponible.';
  }
  if (error instanceof Error) return error.message;
  return 'L’opération a échoué. Réessayez.';
}
