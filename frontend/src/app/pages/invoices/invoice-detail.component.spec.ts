import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { Invoice, Role } from '../../core/models';
import { signInAs } from '../../testing/session';
import { InvoiceDetailComponent } from './invoice-detail.component';

describe('InvoiceDetailComponent', () => {
  let backend: HttpTestingController;
  const issued: Invoice = {
    id: 'i1', number: 'INV-2026-0001', status: 'ISSUED', customer: { id: 'c1', name: 'PT Sinar' },
    issueDate: '2026-03-01', dueDate: '2026-03-31', total: 111000, overdue: false, taxRate: 11, subtotal: 100000,
    taxAmount: 11000, notes: null, paidAt: null, createdAt: '2026-03-01T08:00:00Z',
    lines: [{ lineNo: 1, productId: 'p1', description: 'Keyboard', quantity: 1, unitPrice: 100000, lineTotal: 100000 }],
  };

  function open(role: Role): HTMLElement {
    localStorage.clear();
    signInAs(role);
    TestBed.configureTestingModule({
      imports: [InvoiceDetailComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    backend = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(InvoiceDetailComponent);
    fixture.componentRef.setInput('id', 'i1');
    fixture.detectChanges();
    backend.expectOne('/api/invoices/i1').flush(issued);
    fixture.detectChanges();
    return fixture.nativeElement;
  }

  afterEach(() => backend.verify());

  function buttons(page: HTMLElement): string[] {
    return Array.from(page.querySelectorAll('button')).map((b) => b.textContent!.trim());
  }

  it('lets staff mark an issued invoice as paid but not void it', () => {
    const page = open('STAFF');
    expect(buttons(page)).toContain('Mark as paid');
    expect(buttons(page)).not.toContain('Void');
  });

  it('offers void to an admin', () => {
    expect(buttons(open('ADMIN'))).toContain('Void');
  });

  it('downloads the PDF under the invoice number', () => {
    const page = open('STAFF');
    const createUrl = spyOn(URL, 'createObjectURL').and.returnValue('blob:pdf');
    spyOn(URL, 'revokeObjectURL');
    let saved: HTMLAnchorElement | undefined;
    spyOn(HTMLAnchorElement.prototype, 'click').and.callFake(function (this: HTMLAnchorElement) {
      saved = this;
    });

    (Array.from(page.querySelectorAll('button')).find((b) => b.textContent!.includes('Download PDF')) as HTMLButtonElement).click();
    const request = backend.expectOne('/api/invoices/i1/pdf');
    expect(request.request.responseType).toBe('blob');
    request.flush(new Blob(['%PDF-1.4'], { type: 'application/pdf' }));

    expect(createUrl).toHaveBeenCalled();
    expect(saved?.download).toBe('INV-2026-0001.pdf');
    expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:pdf');
  });
});
