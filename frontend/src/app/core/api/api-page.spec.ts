import { HttpClient, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { getAllPages } from './api-page';

describe('getAllPages', () => {
  let backend: HttpTestingController;
  let http: HttpClient;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    backend = TestBed.inject(HttpTestingController);
    http = TestBed.inject(HttpClient);
  });

  afterEach(() => backend.verify());

  it('follows every page, keeps the filters and preserves the order', () => {
    let result: string[] | undefined;
    getAllPages<string>(http, '/api/v1/players', { teamId: 't1' }).subscribe((items) => (result = items));

    backend.expectOne('/api/v1/players?teamId=t1&page=0&size=100')
      .flush({ content: ['a', 'b'], number: 0, last: false, totalElements: 3 });
    expect(result).toBeUndefined();
    backend.expectOne('/api/v1/players?teamId=t1&page=1&size=100')
      .flush({ content: ['c'], number: 1, last: true, totalElements: 3 });

    expect(result).toEqual(['a', 'b', 'c']);
  });

  it('starts with an empty list on each subscription', () => {
    const source = getAllPages<string>(http, '/api/v1/players');
    const results: string[][] = [];
    for (let i = 0; i < 2; i++) {
      source.subscribe((items) => results.push(items));
      backend.expectOne('/api/v1/players?page=0&size=100')
        .flush({ content: ['a'], number: 0, last: true, totalElements: 1 });
    }
    expect(results).toEqual([['a'], ['a']]);
  });
});
