import { Location } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { SetPasswordComponent } from './set-password.component';

describe('SetPasswordComponent', () => {
  let fixture: ComponentFixture<SetPasswordComponent>;
  let backend: HttpTestingController;
  let router: Router;
  let location: Location;

  function open(token: string): void {
    localStorage.clear();
    TestBed.configureTestingModule({
      imports: [SetPasswordComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    backend = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    location = TestBed.inject(Location);
    spyOn(router, 'navigateByUrl').and.resolveTo(true);
    spyOn(location, 'replaceState');
    spyOn(SetPasswordComponent.prototype as unknown as { readToken(): string }, 'readToken').and.returnValue(token);
    fixture = TestBed.createComponent(SetPasswordComponent);
    fixture.detectChanges();
  }

  afterEach(() => backend.verify());

  it('greets an invited user, takes the token out of the address bar and signs them in', () => {
    open('invite-token');
    expect(location.replaceState).toHaveBeenCalledWith('/set-password');
    const check = backend.expectOne('/api/auth/link');
    expect(check.request.body).toEqual({ token: 'invite-token' });
    check.flush({ purpose: 'INVITATION', fullName: 'Budi', email: 'budi@example.com', companyName: 'Acme' });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Welcome, Budi');
    expect(fixture.nativeElement.textContent).toContain('Acme');

    fixture.componentInstance.form.setValue({ password: 'kopi-pagi-99', repeat: 'kopi-pagi-99' });
    fixture.componentInstance.submit();
    const save = backend.expectOne('/api/auth/password');
    expect(save.request.body).toEqual({ token: 'invite-token', password: 'kopi-pagi-99' });
    save.flush({
      accessToken: 't', tokenType: 'Bearer', expiresIn: 900,
      user: { id: 'u', fullName: 'Budi', email: 'budi@example.com', role: 'STAFF', tenantId: 't1', companyName: 'Acme' },
    });
    expect(router.navigateByUrl).toHaveBeenCalledWith('/dashboard');
  });

  it('checks that both passwords match before sending', () => {
    open('reset-token');
    backend.expectOne('/api/auth/link').flush({ purpose: 'PASSWORD_RESET', fullName: 'Ana', email: 'a@example.com', companyName: 'Acme' });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Choose a new password');
    fixture.componentInstance.form.setValue({ password: 'kopi-pagi-99', repeat: 'kopi-pagi-98' });
    fixture.componentInstance.submit();
    expect(fixture.componentInstance.error()).toContain('not the same');
  });

  it('explains an expired or used link and offers a new one', () => {
    open('old-token');
    backend.expectOne('/api/auth/link').flush({ code: 'LINK_INVALID' }, { status: 410, statusText: 'Gone' });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('This link no longer works');
    expect(fixture.nativeElement.querySelector('a').getAttribute('href')).toBe('/forgot-password');
  });

  it('without a token there is nothing to check', () => {
    open('');
    backend.expectNone('/api/auth/link');
    expect(fixture.componentInstance.invalid()).toBeTrue();
  });
});
