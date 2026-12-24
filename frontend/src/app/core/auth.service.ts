import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, catchError, finalize, map, of, shareReplay, tap, throwError } from 'rxjs';

import { LinkInfo, SessionResponse, TokenResponse, UserInfo } from './models';

const STORAGE_KEY = 'erp.user';

/**
 * The signed-in session. The tokens live in HttpOnly cookies set by the backend, which no
 * script can read, so an XSS bug cannot steal them. Only the user's name and role are kept
 * here (and in localStorage, so a reload shows the right menu); they are not secret and give
 * no access on their own.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly current = signal<UserInfo | null>(this.restore());
  /** One refresh at a time: parallel requests that all got a 401 share it. */
  private refreshing: Observable<void> | null = null;

  readonly user = this.current.asReadonly();
  readonly isLoggedIn = computed(() => this.current() !== null);
  readonly isPlatformAdmin = computed(() => this.current()?.role === 'SUPER_ADMIN');
  readonly isAdmin = computed(() => this.current()?.role === 'ADMIN');

  /** Where a signed-in user starts, by role. */
  homeUrl(): string {
    return this.isPlatformAdmin() ? '/platform' : '/dashboard';
  }

  options(): Observable<{ signupEnabled: boolean }> {
    return this.http.get<{ signupEnabled: boolean }>('/api/auth/options');
  }

  login(email: string, password: string): Observable<TokenResponse> {
    return this.http
      .post<TokenResponse>('/api/auth/login', { email, password })
      .pipe(tap((response) => this.store(response.user)));
  }

  register(request: { companyName: string; fullName: string; email: string; password: string }): Observable<TokenResponse> {
    return this.http.post<TokenResponse>('/api/auth/register', request).pipe(tap((response) => this.store(response.user)));
  }

  /** The backend ends every other session and sets new cookies for this one. */
  changePassword(currentPassword: string, newPassword: string): Observable<TokenResponse> {
    return this.http
      .post<TokenResponse>('/api/account/password', { currentPassword, newPassword })
      .pipe(tap((response) => this.store(response.user)));
  }

  /** Always answered the same, whether the e-mail has an account or not. */
  requestPasswordReset(email: string): Observable<void> {
    return this.http.post<void>('/api/auth/password-reset', { email });
  }

  inspectLink(token: string): Observable<LinkInfo> {
    return this.http.post<LinkInfo>('/api/auth/link', { token });
  }

  /** Chooses a password with an invitation or reset link, and signs in. */
  setPassword(token: string, password: string): Observable<TokenResponse> {
    return this.http
      .post<TokenResponse>('/api/auth/password', { token, password })
      .pipe(tap((response) => this.store(response.user)));
  }

  /**
   * Renews the session cookies with the refresh cookie. "Superseded" means another tab
   * refreshed a moment ago: the browser already holds the new cookies, so that counts as done.
   */
  refresh(): Observable<void> {
    if (!this.refreshing) {
      this.refreshing = this.http.post<SessionResponse>('/api/auth/refresh', null).pipe(
        tap((response) => this.store(response.user)),
        map(() => undefined),
        catchError((error: unknown) =>
          error instanceof HttpErrorResponse && error.error?.code === 'REFRESH_SUPERSEDED'
            ? of(undefined)
            : throwError(() => error),
        ),
        finalize(() => (this.refreshing = null)),
        shareReplay(1),
      );
    }
    return this.refreshing;
  }

  /** Signs out here and on the server, which revokes this browser's refresh token. */
  logout(): void {
    this.http.post<void>('/api/auth/logout', null).subscribe({ error: () => undefined });
    this.endSession();
  }

  /** The session could not be renewed (expired, ended by an admin, company suspended). */
  endSession(): void {
    localStorage.removeItem(STORAGE_KEY);
    this.current.set(null);
    this.router.navigateByUrl('/login');
  }

  private store(user: UserInfo): void {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(user));
    this.current.set(user);
  }

  private restore(): UserInfo | null {
    try {
      return JSON.parse(localStorage.getItem(STORAGE_KEY) ?? 'null') as UserInfo | null;
    } catch {
      return null;
    }
  }
}
