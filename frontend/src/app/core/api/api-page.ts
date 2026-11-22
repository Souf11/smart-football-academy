import { HttpClient, HttpParams } from '@angular/common/http';
import { EMPTY, Observable, defer, expand, reduce } from 'rxjs';

export interface ApiPage<T> {
  content: T[];
  number: number;
  last: boolean;
  totalElements: number;
}

export function getAllPages<T>(
  http: HttpClient,
  url: string,
  params: HttpParams | Record<string, string> = {},
): Observable<T[]> {
  const query = params instanceof HttpParams ? params : new HttpParams({ fromObject: params });
  const fetchPage = (page: number) =>
    http.get<ApiPage<T>>(url, { params: query.set('page', page).set('size', 100) });

  return defer(() => fetchPage(0).pipe(
    expand((page) => page.last ? EMPTY : fetchPage(page.number + 1)),
    reduce((items, page) => {
      items.push(...page.content);
      return items;
    }, [] as T[]),
  ));
}
