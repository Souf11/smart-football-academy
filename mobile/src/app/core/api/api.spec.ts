import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Api, apiError } from './api';

describe('Api.list', () => {
  let api: Api;
  let backend: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    api = TestBed.inject(Api);
    backend = TestBed.inject(HttpTestingController);
  });

  afterEach(() => backend.verify());

  it('follows pages until the last one', () => {
    let result: string[] | undefined;
    api.list<string>('/players').subscribe((items) => (result = items));
    backend.expectOne('/api/v1/players?page=0&size=100').flush({ content: ['a'], last: false });
    backend.expectOne('/api/v1/players?page=1&size=100').flush({ content: ['b'], last: true });
    expect(result).toEqual(['a', 'b']);
  });

  it('stops at the total number of pages', () => {
    let result: string[] | undefined;
    api.list<string>('/players').subscribe((items) => (result = items));
    backend.expectOne('/api/v1/players?page=0&size=100').flush({ content: ['a'], page: { totalPages: 2 } });
    backend.expectOne('/api/v1/players?page=1&size=100').flush({ content: ['b'], page: { totalPages: 2 } });
    expect(result).toEqual(['a', 'b']);
  });
});

describe('apiError', () => {
  const message = (status: number, detail: string) => apiError(new HttpErrorResponse({ status, error: { detail } }));

  it('shows validation details but hides server error details', () => {
    expect(message(400, 'Date invalide')).toBe('Date invalide');
    expect(message(500, 'stack trace')).toBe('Cette opération est temporairement indisponible.');
  });
});
