import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed, fakeAsync, tick } from '@angular/core/testing';
import { AuthService } from '../services/auth.service';
import { apiAuthInterceptor } from './api-auth.interceptor';

describe('apiAuthInterceptor', () => {
  let auth: jasmine.SpyObj<AuthService>;
  let backend: HttpTestingController;
  let http: HttpClient;

  beforeEach(() => {
    auth = jasmine.createSpyObj<AuthService>('AuthService', ['accessToken', 'expireSession']);
    auth.accessToken.and.resolveTo('token');
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([apiAuthInterceptor])),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: auth },
      ],
    });
    backend = TestBed.inject(HttpTestingController);
    http = TestBed.inject(HttpClient);
  });

  afterEach(() => backend.verify());

  it('adds the bearer token to API requests', fakeAsync(() => {
    http.get('/api/v1/players').subscribe();
    tick();
    const request = backend.expectOne('/api/v1/players');
    expect(request.request.headers.get('Authorization')).toBe('Bearer token');
    request.flush({});
  }));

  it('does not leak the token to other origins', () => {
    http.get('https://storage.example/upload').subscribe();
    const request = backend.expectOne('https://storage.example/upload');
    expect(request.request.headers.has('Authorization')).toBeFalse();
    expect(auth.accessToken).not.toHaveBeenCalled();
    request.flush({});
  });

  for (const [status, expirations] of [[401, 1], [403, 0]]) {
    it(`expires the session ${expirations} time(s) on ${status} and rethrows`, fakeAsync(() => {
      let received: number | undefined;
      http.get('/api/v1/players').subscribe({ error: (error) => (received = error.status) });
      tick();
      backend.expectOne('/api/v1/players').flush(null, { status, statusText: 'Error' });
      expect(received).toBe(status);
      expect(auth.expireSession).toHaveBeenCalledTimes(expirations);
    }));
  }
});
