import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { authInterceptor } from './auth.interceptor';
import { AuthService } from './auth.service';
import { TokenResponse } from './models';

const RESPONSE: TokenResponse = {
  accessToken: 'header.payload.signature',
  tokenType: 'Bearer',
  expiresIn: 900,
  user: { id: 'u1', fullName: 'Ana', email: 'ana@example.com', role: 'ADMIN', tenantId: 't1', companyName: 'Acme' },
};
const UNAUTHORIZED = { status: 401, statusText: 'Unauthorized' };

describe('AuthService and authInterceptor', () => {
  let auth: AuthService;
  let http: HttpClient;
  let backend: HttpTestingController;
  let router: Router;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(withInterceptors([authInterceptor])), provideHttpClientTesting()],
    });
    auth = TestBed.inject(AuthService);
    http = TestBed.inject(HttpClient);
    backend = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    spyOn(router, 'navigateByUrl').and.resolveTo(true);
  });

  afterEach(() => backend.verify());

  function signIn(): void {
    auth.login('ana@example.com', 'secret-pass').subscribe();
    backend.expectOne('/api/auth/login').flush(RESPONSE);
  }

  it('keeps who is signed in, but never the token: that stays in an HttpOnly cookie', () => {
    signIn();
    expect(auth.isLoggedIn()).toBeTrue();
    expect(auth.user()?.companyName).toBe('Acme');
    const stored = localStorage.getItem('erp.user')!;
    expect(stored).toContain('Ana');
    expect(stored).not.toContain(RESPONSE.accessToken);
    expect(JSON.stringify(localStorage)).not.toContain(RESPONSE.accessToken);
  });

  it('adds no Authorization header: the browser sends the session cookie itself', () => {
    signIn();
    http.get('/api/products').subscribe();
    expect(backend.expectOne('/api/products').request.headers.has('Authorization')).toBeFalse();
  });

  it('renews an expired session once and repeats the request', () => {
    signIn();
    let result: unknown;
    http.get('/api/products').subscribe((body) => (result = body));
    backend.expectOne('/api/products').flush(null, UNAUTHORIZED);
    backend.expectOne('/api/auth/refresh').flush({ expiresIn: 900, user: RESPONSE.user });
    backend.expectOne('/api/products').flush({ content: [] });
    expect(result).toEqual({ content: [] });
    expect(auth.isLoggedIn()).toBeTrue();
  });

  it('shares one renewal between requests that fail at the same time', () => {
    signIn();
    http.get('/api/products').subscribe();
    http.get('/api/customers').subscribe();
    backend.expectOne('/api/products').flush(null, UNAUTHORIZED);
    backend.expectOne('/api/customers').flush(null, UNAUTHORIZED);
    backend.expectOne('/api/auth/refresh').flush({ expiresIn: 900, user: RESPONSE.user });
    backend.expectOne('/api/products').flush({});
    backend.expectOne('/api/customers').flush({});
  });

  it('treats "refreshed by another tab a moment ago" as renewed', () => {
    signIn();
    http.get('/api/products').subscribe();
    backend.expectOne('/api/products').flush(null, UNAUTHORIZED);
    backend.expectOne('/api/auth/refresh').flush({ code: 'REFRESH_SUPERSEDED' }, UNAUTHORIZED);
    backend.expectOne('/api/products').flush({});
    expect(auth.isLoggedIn()).toBeTrue();
  });

  it('signs out when the session cannot be renewed', () => {
    signIn();
    let failed = false;
    http.get('/api/dashboard').subscribe({ error: () => (failed = true) });
    backend.expectOne('/api/dashboard').flush({ code: 'SESSION_ENDED' }, UNAUTHORIZED);
    backend.expectOne('/api/auth/refresh').flush({ code: 'SESSION_ENDED' }, UNAUTHORIZED);

    expect(failed).toBeTrue();
    expect(auth.isLoggedIn()).toBeFalse();
    expect(localStorage.getItem('erp.user')).toBeNull();
    expect(router.navigateByUrl).toHaveBeenCalledWith('/login');
  });

  it('does not try to renew a failed sign-in', () => {
    auth.login('ana@example.com', 'wrong').subscribe({ error: () => undefined });
    backend.expectOne('/api/auth/login').flush({ code: 'INVALID_CREDENTIALS' }, UNAUTHORIZED);
    backend.expectNone('/api/auth/refresh');
  });

  it('signing out tells the server, which revokes the refresh token', () => {
    signIn();
    auth.logout();
    backend.expectOne('/api/auth/logout').flush(null, { status: 204, statusText: 'No Content' });
    expect(auth.isLoggedIn()).toBeFalse();
    expect(router.navigateByUrl).toHaveBeenCalledWith('/login');
  });

  it('knows the role: a platform admin starts on the companies page', () => {
    auth.login('root@example.com', 'secret-pass').subscribe();
    backend.expectOne('/api/auth/login').flush({
      ...RESPONSE,
      user: { ...RESPONSE.user, role: 'SUPER_ADMIN', tenantId: null, companyName: null },
    });
    expect(auth.isPlatformAdmin()).toBeTrue();
    expect(auth.isAdmin()).toBeFalse();
    expect(auth.homeUrl()).toBe('/platform');
  });

  it('signs in after choosing a password through an e-mailed link', () => {
    auth.setPassword('link-token', 'my-own-pass-1').subscribe();
    const request = backend.expectOne('/api/auth/password');
    expect(request.request.body).toEqual({ token: 'link-token', password: 'my-own-pass-1' });
    request.flush(RESPONSE);
    expect(auth.isLoggedIn()).toBeTrue();
  });
});
