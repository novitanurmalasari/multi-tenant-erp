import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';

import { AuthService } from './auth.service';
import { Role } from './models';

/**
 * The guards only shape the UI: the backend checks every request on its own, whatever the
 * browser shows. If the stored session has expired, the first API call renews it or signs out.
 */
export const authGuard: CanActivateFn = () =>
  inject(AuthService).isLoggedIn() ? true : inject(Router).parseUrl('/login');

export const guestGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  return auth.isLoggedIn() ? inject(Router).parseUrl(auth.homeUrl()) : true;
};

/** Only for the given roles; anyone else goes to their own start page. */
export function roleGuard(...roles: Role[]): CanActivateFn {
  return () => {
    const auth = inject(AuthService);
    const role = auth.user()?.role;
    return role && roles.includes(role) ? true : inject(Router).parseUrl(auth.homeUrl());
  };
}
