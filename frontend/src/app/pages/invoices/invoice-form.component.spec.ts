import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { Customer, Product } from '../../core/models';
import { signInAs } from '../../testing/session';
import { InvoiceFormComponent } from './invoice-form.component';

describe('InvoiceFormComponent', () => {
  let backend: HttpTestingController;
  let fixture: ComponentFixture<InvoiceFormComponent>;
  const ani: Customer = { id: 'c1', name: 'Ani', email: null, phone: null, address: null, version: 0 };
  const keyboard: Product = { id: 'p1', sku: 'KB-1', name: 'Keyboard', unitPrice: 649000, stockQuantity: 25, version: 0, updatedAt: '' };
  const page = <T>(content: T[]) => ({ content, page: 0, size: 100, totalElements: content.length, totalPages: 1 });

  function open(customers: Customer[], products: Product[]): InvoiceFormComponent {
    localStorage.clear();
    signInAs('STAFF');
    TestBed.configureTestingModule({
      imports: [InvoiceFormComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(InvoiceFormComponent);
    fixture.detectChanges();
    backend.expectOne((r) => r.url === '/api/customers').flush(page(customers));
    backend.expectOne((r) => r.url === '/api/products').flush(page(products));
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  afterEach(() => backend.verify());

  it('explains what is missing when there are no customers or products', () => {
    open([], []);
    const text = fixture.nativeElement.textContent;
    expect(text).toContain('An invoice needs at least one');
    expect(text).toContain('customer');
    expect(text).toContain('product');
  });

  it('fills in the product price and previews the totals with tax', () => {
    const form = open([ani], [keyboard]);
    form.lines.at(0).patchValue({ productId: 'p1', quantity: 2 });
    form.usePrice(0);
    expect(form.lines.at(0).value.unitPrice).toBe(649000);
    expect(form.lineTotal(0)).toBe(1_298_000);
    expect(form.totals()).toEqual({ subtotal: 1_298_000, tax: 142_780, total: 1_440_780 });
  });

  it('cannot be saved without a customer, a product or a positive quantity', () => {
    const form = open([ani], [keyboard]);
    expect(form.form.invalid).toBeTrue();
    form.form.patchValue({ customerId: 'c1' });
    form.lines.at(0).patchValue({ productId: 'p1', quantity: 0 });
    expect(form.form.invalid).toBeTrue();
    form.lines.at(0).patchValue({ quantity: 1 });
    expect(form.form.valid).toBeTrue();
  });

  it('keeps at least one line', () => {
    const form = open([ani], [keyboard]);
    form.addLine();
    fixture.detectChanges();
    expect(form.lines.length).toBe(2);
    const remove: HTMLButtonElement[] = Array.from(fixture.nativeElement.querySelectorAll('button[aria-label="Remove line"]'));
    remove[0].click();
    fixture.detectChanges();
    expect(form.lines.length).toBe(1);
    expect(fixture.nativeElement.querySelector('button[aria-label="Remove line"]').disabled).toBeTrue();
  });

  it('saves a draft and opens it', () => {
    const form = open([ani], [keyboard]);
    const navigate = spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(true);
    form.form.patchValue({ customerId: 'c1', dueDate: '2027-01-31', notes: '' });
    form.lines.at(0).patchValue({ productId: 'p1', quantity: 3, unitPrice: 600000 });
    form.save();
    const request = backend.expectOne('/api/invoices');
    expect(request.request.body).toEqual({
      customerId: 'c1', dueDate: '2027-01-31', taxRate: 11, notes: null,
      lines: [{ productId: 'p1', quantity: 3, unitPrice: 600000 }],
    });
    request.flush({ id: 'i9' });
    expect(navigate).toHaveBeenCalledWith(['/invoices', 'i9']);
  });

  it('shows the backend message and allows another try when saving fails', () => {
    const form = open([ani], [keyboard]);
    form.form.patchValue({ customerId: 'c1' });
    form.lines.at(0).patchValue({ productId: 'p1', quantity: 1, unitPrice: 1 });
    form.save();
    expect(form.busy()).toBeTrue();
    backend.expectOne('/api/invoices').flush(
      { status: 422, code: 'VALIDATION_FAILED', detail: 'Due date must not be in the past.' },
      { status: 422, statusText: 'Unprocessable Entity' },
    );
    fixture.detectChanges();
    expect(form.busy()).toBeFalse();
    expect(fixture.nativeElement.querySelector('.alert-error')).not.toBeNull();
  });
});
