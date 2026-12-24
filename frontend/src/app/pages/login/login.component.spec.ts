import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { LoginComponent } from './login.component';

describe('LoginComponent', () => {
  let fixture: ComponentFixture<LoginComponent>;
  let backend: HttpTestingController;
  let router: Router;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      imports: [LoginComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    backend = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    spyOn(router, 'navigateByUrl').and.resolveTo(true);
    fixture = TestBed.createComponent(LoginComponent);
    fixture.detectChanges();
  });

  afterEach(() => backend.verify());

  it('offers sign-up only when the backend allows it', () => {
    backend.expectOne('/api/auth/options').flush({ signupEnabled: false });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).not.toContain('Create a company workspace');
  });

  it('shows the sign-up link when sign-up is open', () => {
    backend.expectOne('/api/auth/options').flush({ signupEnabled: true });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Create a company workspace');
  });

  it('signs in and goes to the start page of the role', () => {
    backend.expectOne('/api/auth/options').flush({ signupEnabled: true });
    fixture.componentInstance.form.patchValue({ email: 'root@example.com', password: 'platform-pass-1' });
    fixture.componentInstance.submit();
    backend.expectOne('/api/auth/login').flush({
      accessToken: 't', tokenType: 'Bearer', expiresIn: 900,
      user: { id: 'u', fullName: 'Root', email: 'root@example.com', role: 'SUPER_ADMIN', tenantId: null,
        companyName: null },
    });
    expect(router.navigateByUrl).toHaveBeenCalledWith('/platform');
  });

  it('links to "forgot password" on the sign-in form only', () => {
    backend.expectOne('/api/auth/options').flush({ signupEnabled: true });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('a.forgot').getAttribute('href')).toBe('/forgot-password');
    fixture.componentInstance.switchMode('register');
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('a.forgot')).toBeNull();
  });

  it('shows the backend message when sign-in is refused', () => {
    backend.expectOne('/api/auth/options').flush({ signupEnabled: true });
    fixture.componentInstance.form.patchValue({ email: 'a@example.com', password: 'whatever-1' });
    fixture.componentInstance.submit();
    backend.expectOne('/api/auth/login').flush(
      { status: 429, code: 'TOO_MANY_ATTEMPTS', detail: 'Too many failed sign-ins for this e-mail.' },
      { status: 429, statusText: 'Too Many Requests' },
    );
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.alert-error').textContent).toContain('Too many failed sign-ins');
  });
});
