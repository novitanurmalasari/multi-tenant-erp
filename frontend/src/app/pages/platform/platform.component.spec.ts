import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { Company } from '../../core/models';
import { signInAs } from '../../testing/session';
import { PlatformComponent } from './platform.component';

describe('PlatformComponent', () => {
  let fixture: ComponentFixture<PlatformComponent>;
  let backend: HttpTestingController;

  const active: Company = {
    id: 'c1', name: 'Toko Maju', schemaName: 'tenant_aaa', status: 'ACTIVE', statusChangedAt: null,
    createdAt: '2026-01-01T00:00:00Z', users: 2, schemaVersion: '3', pendingMigrations: 0,
  };
  const suspended: Company = { ...active, id: 'c2', name: 'Late Payer', status: 'SUSPENDED', pendingMigrations: 1 };

  beforeEach(() => {
    localStorage.clear();
    signInAs('SUPER_ADMIN');
    TestBed.configureTestingModule({
      imports: [PlatformComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(PlatformComponent);
    fixture.detectChanges();
    backend.expectOne('/api/platform/companies').flush([active, suspended]);
    fixture.detectChanges();
  });

  afterEach(() => backend.verify());

  function rows(): HTMLElement[] {
    return Array.from(fixture.nativeElement.querySelectorAll('tbody tr'));
  }

  it('lists companies with status and migration state', () => {
    expect(rows()[0].textContent).toContain('Toko Maju');
    expect(rows()[0].textContent).toContain('up to date');
    expect(rows()[1].textContent).toContain('Suspended');
    expect(rows()[1].textContent).toContain('1 pending');
  });

  it('offers delete only for a suspended company', () => {
    expect(rows()[0].textContent).toContain('Suspend');
    expect(rows()[0].textContent).not.toContain('Delete');
    expect(rows()[1].textContent).toContain('Delete');
  });

  it('enables the delete button only when the exact company name is typed', () => {
    const component = fixture.componentInstance;
    component.startDelete(suspended);
    fixture.detectChanges();
    const button = (): HTMLButtonElement => fixture.nativeElement.querySelector('.danger-card .btn-danger');
    expect(button().disabled).toBeTrue();

    component.confirmName = 'late payer';
    fixture.detectChanges();
    expect(button().disabled).toBeTrue();

    component.confirmName = 'Late Payer';
    fixture.detectChanges();
    expect(button().disabled).toBeFalse();

    component.remove(suspended);
    backend.expectOne((r) => r.method === 'DELETE' && r.url === '/api/platform/companies/c2').flush(null);
    backend.expectOne('/api/platform/companies').flush([active]);
  });
});
