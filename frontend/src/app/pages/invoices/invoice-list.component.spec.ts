import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { InvoiceSummary } from '../../core/models';
import { signInAs } from '../../testing/session';
import { InvoiceListComponent } from './invoice-list.component';

describe('InvoiceListComponent', () => {
  let backend: HttpTestingController;
  let fixture: ComponentFixture<InvoiceListComponent>;

  const draft: InvoiceSummary = {
    id: 'i1', number: null, status: 'DRAFT', customer: { id: 'c1', name: 'Ani' },
    issueDate: null, dueDate: '2026-12-31', total: 100000, overdue: false,
  };
  const late: InvoiceSummary = {
    ...draft, id: 'i2', number: 'INV-2026-0001', status: 'ISSUED', issueDate: '2026-11-01', dueDate: '2026-11-15', overdue: true,
  };

  function open(status: string | null): void {
    localStorage.clear();
    signInAs('STAFF');
    TestBed.configureTestingModule({
      imports: [InvoiceListComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(InvoiceListComponent);
    if (status !== null) {
      fixture.componentRef.setInput('status', status);
    }
    fixture.detectChanges();
  }

  function flush(content: InvoiceSummary[]): void {
    backend.expectOne((r) => r.url === '/api/invoices').flush({
      content, page: 0, size: 20, totalElements: content.length, totalPages: 1,
    });
    fixture.detectChanges();
  }

  afterEach(() => backend.verify());

  it('lists invoices, shows drafts without a number and marks overdue due dates', () => {
    open(null);
    flush([draft, late]);
    const page: HTMLElement = fixture.nativeElement;
    expect(page.textContent).toContain('Draft');
    expect(page.textContent).toContain('INV-2026-0001');
    expect(page.querySelectorAll('td.text-danger').length).toBe(1);
  });

  it('starts filtered by the status from the link, e.g. from the dashboard', () => {
    open('ISSUED');
    const request = backend.expectOne((r) => r.url === '/api/invoices');
    expect(request.request.params.get('status')).toBe('ISSUED');
    request.flush({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role=tab].active').textContent.trim()).toBe('Issued');
    expect(fixture.nativeElement.textContent).toContain('No invoices here yet.');
  });

  it('sends no status for "All" and reloads from the first page when a tab is chosen', () => {
    open(null);
    const first = backend.expectOne((r) => r.url === '/api/invoices');
    expect(first.request.params.has('status')).toBeFalse();
    first.flush({ content: [draft], page: 0, size: 20, totalElements: 1, totalPages: 1 });
    fixture.detectChanges();
    const tabs: HTMLButtonElement[] = Array.from(fixture.nativeElement.querySelectorAll('[role=tab]'));
    tabs.find((t) => t.textContent?.trim() === 'Paid')!.click();
    const next = backend.expectOne((r) => r.url === '/api/invoices');
    expect(next.request.params.get('status')).toBe('PAID');
    expect(next.request.params.get('page')).toBe('0');
    next.flush({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
  });

  it('says in plain words when an unpaid invoice is due', () => {
    open(null);
    flush([]);
    const list = fixture.componentInstance;
    const today = new Date(2026, 11, 24);
    const issued = (dueDate: string) => ({ ...late, overdue: false, dueDate });
    expect(list.dueHint(issued('2026-12-21'), today)).toBe('3 days late');
    expect(list.dueHint(issued('2026-12-23'), today)).toBe('1 day late');
    expect(list.dueHint(issued('2026-12-24'), today)).toBe('due today');
    expect(list.dueHint(issued('2026-12-25'), today)).toBe('due tomorrow');
    expect(list.dueHint(issued('2027-01-23'), today)).toBe('in 30 days');
    expect(list.dueHint({ ...draft }, today)).toBe('');
    expect(list.dueHint({ ...late, status: 'PAID' }, today)).toBe('');
  });

  it('says it is loading instead of "no invoices" until the list arrives', () => {
    open(null);
    expect(fixture.nativeElement.textContent).toContain('Loading');
    expect(fixture.nativeElement.textContent).not.toContain('No invoices here yet.');
    flush([]);
    expect(fixture.nativeElement.textContent).toContain('No invoices here yet.');
  });

  it('marks late rows and shows the customer initials', () => {
    open(null);
    flush([late]);
    const row: HTMLElement = fixture.nativeElement.querySelector('tbody tr');
    expect(row.classList).toContain('row-late');
    expect(row.querySelector('.avatar')?.textContent?.trim()).toBe('A');
    expect(row.querySelector('.due-hint')?.textContent).toContain('late');
  });
});
