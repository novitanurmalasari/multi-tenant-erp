import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { AuditEvent, Role } from '../../core/models';
import { signInAs } from '../../testing/session';
import { ActivityComponent } from './activity.component';

describe('ActivityComponent', () => {
  let backend: HttpTestingController;

  const events: AuditEvent[] = [
    { occurredAt: '2026-01-02T08:00:00Z', tenantId: 't1', companyName: 'Acme', actorName: 'Ana', action: 'INVOICE_VOIDED',
      target: 'INV-2026-0001', ip: '10.0.0.1' },
    { occurredAt: '2026-01-01T08:00:00Z', tenantId: 't1', companyName: 'Acme', actorName: 'Ana', action: 'LOGIN_SUCCEEDED',
      target: 'ana@example.com', ip: '10.0.0.1' },
  ];

  function open(role: Role) {
    localStorage.clear();
    signInAs(role);
    TestBed.configureTestingModule({
      imports: [ActivityComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    backend = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(ActivityComponent);
    fixture.detectChanges();
    return fixture;
  }

  afterEach(() => backend.verify());

  it('reads the company trail for an admin and filters it', () => {
    const fixture = open('ADMIN');
    backend.expectOne((r) => r.url === '/api/audit').flush(events);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelectorAll('tbody tr').length).toBe(2);
    expect(fixture.nativeElement.textContent).toContain('Invoice voided');

    fixture.componentInstance.filter = 'voided';
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelectorAll('tbody tr').length).toBe(1);
  });

  it('reads the whole platform for the platform admin, with a company column', () => {
    const fixture = open('SUPER_ADMIN');
    backend.expectOne((r) => r.url === '/api/platform/audit').flush(events);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('thead').textContent).toContain('Company');
  });
});
