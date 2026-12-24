import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, switchMap, throwError } from 'rxjs';

import { AuthService } from './auth.service';

/**
 * The session cookies travel by themselves, and Angular adds the CSRF header to changes. This
 * interceptor handles the short life of the access token: on a 401 it renews the session once
 * and repeats the request; if that is not possible (signed out elsewhere, deactivated,
 * company suspended), it signs the user out.
 */
export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const auth = inject(AuthService);
  if (request.url.startsWith('/api/auth/')) {
    return next(request);
  }
  return next(request).pipe(
    catchError((error: unknown) => {
      if (!(error instanceof HttpErrorResponse) || error.status !== 401 || !auth.isLoggedIn()) {
        return throwError(() => error);
      }
      const retry = next(request).pipe(
        catchError((retryError: unknown) => {
          if (retryError instanceof HttpErrorResponse && retryError.status === 401) {
            auth.endSession();
          }
          return throwError(() => retryError);
        }),
      );
      return auth.refresh().pipe(
        catchError(() => {
          auth.endSession();
          return throwError(() => error);
        }),
        switchMap(() => retry),
      );
    }),
  );
};
