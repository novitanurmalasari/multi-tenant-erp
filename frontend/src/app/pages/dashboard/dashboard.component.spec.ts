import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { Dashboard } from '../../core/models';
import { signInAs } from '../../testing/session';
import { DashboardComponent } from './dashboard.component';

describe('DashboardComponent', () => {
  let backend: HttpTestingController;
  let fixture: ComponentFixture<DashboardComponent>;

  const dashboard: Dashboard = {
    products: 12,
    customers: 7,
    invoices: {
      DRAFT: { count: 3, amount: 0 },
      ISSUED: { count: 4, amount: 2_500_000 },
      PAID: { count: 9, amount: 9_000_000 },
      VOID: { count: 1, amount: 0 },
    },
    overdueInvoices: 2,
    paidThisMonth: 1_000_000,
    lowStock: [
      { id: 'p1', sku: 'KB-1', name: 'Keyboard', unitPrice: 1, stockQuantity: 0, version: 0, updatedAt: '' },
    ],
  };

  beforeEach(() => {
    localStorage.clear();
    signInAs('STAFF');
    TestBed.configureTestingModule({
      imports: [DashboardComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
  });

  afterEach(() => backend.verify());

  it('shows the figures, flags overdue invoices and marks sold-out products', () => {
    backend.expectOne('/api/dashboard').flush(dashboard);
    fixture.detectChanges();
    const page: HTMLElement = fixture.nativeElement;
    expect(page.querySelector('.stat-warning')?.textContent).toContain('2');
    expect(page.textContent).toContain('Keyboard');
    expect(page.querySelector('.text-danger')?.textContent?.trim()).toBe('0');
    expect(page.textContent).toContain('4 invoices');
  });

  it('says so when no product is low on stock', () => {
    backend.expectOne('/api/dashboard').flush({ ...dashboard, overdueInvoices: 0, lowStock: [] });
    fixture.detectChanges();
    const page: HTMLElement = fixture.nativeElement;
    expect(page.textContent).toContain('Every product has more than 5 in stock.');
    expect(page.querySelector('.stat-warning')).toBeNull();
  });

  it('shows the backend message when loading fails', () => {
    backend.expectOne('/api/dashboard').flush(
      { status: 500, detail: 'Something went wrong on our side.' },
      { status: 500, statusText: 'Server Error' },
    );
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.alert-error')).not.toBeNull();
    expect(fixture.nativeElement.textContent).not.toContain('Loading');
  });

  it('greets the signed-in user by first name for the time of day', () => {
    backend.expectOne('/api/dashboard').flush(dashboard);
    fixture.detectChanges();
    const page = fixture.componentInstance;
    expect(page.greeting(new Date(2026, 0, 1, 8))).toBe('Good morning');
    expect(page.greeting(new Date(2026, 0, 1, 14))).toBe('Good afternoon');
    expect(page.greeting(new Date(2026, 0, 1, 20))).toBe('Good evening');
    expect(fixture.nativeElement.querySelector('h1').textContent).toContain(', ' + page.firstName());
  });
});
