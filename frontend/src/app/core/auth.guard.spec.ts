import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, CanActivateFn, Router, RouterStateSnapshot, UrlTree, provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';

import { signInAs } from '../testing/session';
import { authGuard, guestGuard, roleGuard } from './auth.guard';

describe('route guards', () => {
  beforeEach(() => localStorage.clear());

  function run(guard: CanActivateFn): true | string {
    TestBed.resetTestingModule(); // a fresh AuthService reads the user stored by signInAs
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient()] });
    const result = TestBed.runInInjectionContext(() =>
      guard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot),
    ) as boolean | UrlTree;
    return result === true ? true : TestBed.inject(Router).serializeUrl(result as UrlTree);
  }

  it('sends visitors without a session to the sign-in page', () => {
    expect(run(authGuard)).toBe('/login');
    expect(run(guestGuard)).toBeTrue();
  });

  it('lets a signed-in user in and keeps them off the sign-in page', () => {
    signInAs('STAFF');
    expect(run(authGuard)).toBeTrue();
    expect(run(guestGuard)).toBe('/dashboard');
  });

  it('opens a page only for the listed roles and sends others to their start page', () => {
    signInAs('STAFF');
    expect(run(roleGuard('ADMIN'))).toBe('/dashboard');
    expect(run(roleGuard('ADMIN', 'STAFF'))).toBeTrue();
  });

  it('keeps the platform admin away from company pages', () => {
    signInAs('SUPER_ADMIN');
    expect(run(roleGuard('ADMIN', 'STAFF'))).toBe('/platform');
    expect(run(roleGuard('SUPER_ADMIN'))).toBeTrue();
    expect(run(guestGuard)).toBe('/platform');
  });
});
