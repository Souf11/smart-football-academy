import { DestroyRef, inject, signal } from '@angular/core';
import { Observable, Subscription, finalize, from, mergeMap, toArray } from 'rxjs';
import { apiError } from './api';

export class RequestState<T> {
  readonly value = signal<T | null>(null);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);
  private request?: Subscription;

  constructor() {
    inject(DestroyRef).onDestroy(() => this.request?.unsubscribe());
  }

  load(source: Observable<T>): void {
    this.reset();
    this.loading.set(true);
    this.request = source.pipe(finalize(() => this.loading.set(false))).subscribe({
      next: (value) => this.value.set(value),
      error: (error) => this.error.set(apiError(error)),
    });
  }

  reset(): void {
    this.request?.unsubscribe();
    this.value.set(null);
    this.error.set(null);
  }
}

export function every<T, R>(items: T[], fetch: (item: T) => Observable<R>): Observable<R[]> {
  return from(items).pipe(mergeMap(fetch, 5), toArray());
}
