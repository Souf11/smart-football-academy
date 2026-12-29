import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed, fakeAsync, tick } from '@angular/core/testing';
import { AuthService } from '../services/auth.service';
import { authInterceptor } from './auth.interceptor';

describe('authInterceptor', () => {
  let auth: jasmine.SpyObj<AuthService>;
  let backend: HttpTestingController;
  let http: HttpClient;

  beforeEach(() => {
    auth = jasmine.createSpyObj<AuthService>('AuthService', ['accessToken']);
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: auth },
      ],
    });
    backend = TestBed.inject(HttpTestingController);
    http = TestBed.inject(HttpClient);
  });

  afterEach(() => backend.verify());

  it('refreshes a rejected token and retries once', fakeAsync(() => {
    auth.accessToken.and.returnValues(Promise.resolve('old'), Promise.resolve('new'));
    let status: number | undefined;
    http.get('/api/v1/players').subscribe({ error: (error) => (status = error.status) });
    tick();
    backend.expectOne('/api/v1/players').flush(null, { status: 401, statusText: 'Unauthorized' });
    tick();
    const retry = backend.expectOne('/api/v1/players');
    expect(retry.request.headers.get('Authorization')).toBe('Bearer new');
    retry.flush(null, { status: 401, statusText: 'Unauthorized' });
    tick();

    expect(auth.accessToken.calls.argsFor(0)).toEqual([]);
    expect(auth.accessToken.calls.argsFor(1)).toEqual(['old']);
    expect(status).toBe(401);
  }));

  it('does not leak the token to other origins', () => {
    http.get('https://storage.example/upload').subscribe();
    const request = backend.expectOne('https://storage.example/upload');
    expect(request.request.headers.has('Authorization')).toBeFalse();
    expect(auth.accessToken).not.toHaveBeenCalled();
    request.flush({});
  });
});
