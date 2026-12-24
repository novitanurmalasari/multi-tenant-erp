import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { signInAs } from '../../testing/session';
import { ChangePasswordComponent } from './change-password.component';

describe('ChangePasswordComponent', () => {
  let fixture: ComponentFixture<ChangePasswordComponent>;
  let backend: HttpTestingController;
  let router: Router;

  beforeEach(() => {
    localStorage.clear();
    signInAs('STAFF');
    TestBed.configureTestingModule({
      imports: [ChangePasswordComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    backend = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    spyOn(router, 'navigateByUrl').and.resolveTo(true);
    fixture = TestBed.createComponent(ChangePasswordComponent);
    fixture.detectChanges();
  });

  afterEach(() => backend.verify());

  it('warns that other devices will be signed out', () => {
    expect(fixture.nativeElement.textContent).toContain('Other devices where you are signed in will be signed out');
  });

  it('checks that both new passwords are the same before sending anything', () => {
    fixture.componentInstance.form.setValue({ currentPassword: 'Temp0rary1234', newPassword: 'kopi-susu-1', repeat: 'kopi-susu-2' });
    fixture.componentInstance.submit();
    expect(fixture.componentInstance.error()).toContain('not the same');
  });

  it('saves the new password and continues to the start page', () => {
    fixture.componentInstance.form.setValue({ currentPassword: 'Temp0rary1234', newPassword: 'kopi-susu-1', repeat: 'kopi-susu-1' });
    fixture.componentInstance.submit();
    const request = backend.expectOne('/api/account/password');
    expect(request.request.body).toEqual({ currentPassword: 'Temp0rary1234', newPassword: 'kopi-susu-1' });
    request.flush({
      accessToken: 'new', tokenType: 'Bearer', expiresIn: 3600,
      user: { id: 'u-staff', fullName: 'Test', email: 'staff@example.com', role: 'STAFF', tenantId: 't1',
        companyName: 'Acme' },
    });
    expect(router.navigateByUrl).toHaveBeenCalledWith('/dashboard');
  });

  it('shows the password rules the backend applies', () => {
    fixture.componentInstance.form.setValue({ currentPassword: 'Temp0rary1234', newPassword: 'password123', repeat: 'password123' });
    fixture.componentInstance.submit();
    backend.expectOne('/api/account/password').flush(
      { status: 422, code: 'WEAK_PASSWORD', detail: 'This password is too common.' },
      { status: 422, statusText: 'Unprocessable Entity' },
    );
    expect(fixture.componentInstance.error()).toContain('too common');
  });
});
