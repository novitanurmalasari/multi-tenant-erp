import { provideHttpClient } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { Role } from '../core/models';
import { signInAs } from '../testing/session';
import { ShellComponent } from './shell.component';

describe('ShellComponent', () => {
  beforeEach(() => localStorage.clear());

  function navFor(role: Role): string[] {
    signInAs(role);
    TestBed.configureTestingModule({
      imports: [ShellComponent],
      providers: [provideRouter([]), provideHttpClient()],
    });
    const fixture = TestBed.createComponent(ShellComponent);
    fixture.detectChanges();
    const links = fixture.nativeElement.querySelectorAll('nav a') as NodeListOf<HTMLElement>;
    return Array.from(links).map((a) => a.textContent!.trim());
  }

  it('shows staff the daily work only', () => {
    expect(navFor('STAFF')).toEqual(['Dashboard', 'Invoices', 'Products', 'Customers']);
  });

  it('adds users and activity for an admin', () => {
    expect(navFor('ADMIN')).toEqual(['Dashboard', 'Invoices', 'Products', 'Customers', 'Users', 'Activity']);
  });

  it('shows the platform admin companies and activity, no business pages', () => {
    expect(navFor('SUPER_ADMIN')).toEqual(['Companies', 'Activity']);
  });
});
