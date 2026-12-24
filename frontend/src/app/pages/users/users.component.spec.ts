import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { CompanyUser } from '../../core/models';
import { signInAs } from '../../testing/session';
import { UsersComponent } from './users.component';

describe('UsersComponent', () => {
  let fixture: ComponentFixture<UsersComponent>;
  let backend: HttpTestingController;

  const me: CompanyUser = {
    id: 'u-admin', fullName: 'Me', email: 'admin@example.com', role: 'ADMIN', active: true,
    invited: false, createdAt: '2026-01-01T00:00:00Z',
  };
  const colleague: CompanyUser = { ...me, id: 'u2', fullName: 'Sari', email: 'sari@example.com', role: 'STAFF' };

  beforeEach(() => {
    localStorage.clear();
    signInAs('ADMIN');
    TestBed.configureTestingModule({
      imports: [UsersComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(UsersComponent);
    fixture.detectChanges();
    backend.expectOne('/api/users').flush([me, colleague]);
    fixture.detectChanges();
  });

  afterEach(() => backend.verify());

  function rowText(index: number): string {
    return (fixture.nativeElement.querySelectorAll('tbody tr')[index] as HTMLElement).textContent!;
  }

  it('offers no actions on the own account', () => {
    expect(rowText(0)).toContain('You');
    expect(rowText(0)).not.toContain('Deactivate');
    expect(rowText(1)).toContain('Make admin');
    expect(rowText(1)).toContain('Deactivate');
  });

  it('invites by e-mail: the admin never sees a password', () => {
    const component = fixture.componentInstance;
    component.form.setValue({ fullName: 'Budi', email: 'budi@example.com', role: 'STAFF' });
    component.invite();
    const request = backend.expectOne('/api/users');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ fullName: 'Budi', email: 'budi@example.com', role: 'STAFF' });
    const budi = { ...colleague, id: 'u3', fullName: 'Budi', email: 'budi@example.com', invited: true };
    request.flush(budi);
    backend.expectOne('/api/users').flush([me, colleague, budi]);
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.alert-success').textContent).toContain('Invitation sent to budi@example.com');
    expect(rowText(2)).toContain('Invited');
    expect(rowText(2)).toContain('Resend invitation');
    expect(rowText(2)).not.toContain('Send reset link');
    expect(fixture.nativeElement.textContent).not.toContain('password:');
  });

  it('sends a reset link to an active colleague, and a new invitation to an invited one', () => {
    const component = fixture.componentInstance;
    expect(rowText(1)).toContain('Send reset link');
    component.reset(colleague);
    backend.expectOne('/api/users/u2/password-reset').flush(colleague);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.alert-success').textContent).toContain('sari@example.com');

    component.resend({ ...colleague, invited: true });
    backend.expectOne('/api/users/u2/invitation').flush({ ...colleague, invited: true });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.alert-success').textContent).toContain('earlier link no longer works');
  });

  it('asks before deactivating, then sends the change', () => {
    const component = fixture.componentInstance;
    component.confirming.set('u2');
    fixture.detectChanges();
    expect(rowText(1)).toContain('Deactivate and sign out now?');

    component.update(colleague, { active: false });
    const request = backend.expectOne('/api/users/u2');
    expect(request.request.method).toBe('PATCH');
    expect(request.request.body).toEqual({ active: false });
    request.flush({ ...colleague, active: false });
    backend.expectOne('/api/users').flush([me, { ...colleague, active: false }]);
    fixture.detectChanges();
    expect(rowText(1)).toContain('Deactivated');
  });
});
