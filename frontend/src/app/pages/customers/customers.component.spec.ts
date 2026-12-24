import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { Customer } from '../../core/models';
import { signInAs } from '../../testing/session';
import { CustomersComponent } from './customers.component';

describe('CustomersComponent', () => {
  let backend: HttpTestingController;
  let fixture: ComponentFixture<CustomersComponent>;
  const ani: Customer = { id: 'c1', name: 'Ani', email: 'ani@example.com', phone: null, address: null, version: 2 };

  function flushList(content: Customer[]): void {
    backend.expectOne((r) => r.url === '/api/customers' && r.method === 'GET').flush({
      content, page: 0, size: 20, totalElements: content.length, totalPages: 1,
    });
    fixture.detectChanges();
  }

  beforeEach(() => {
    localStorage.clear();
    signInAs('STAFF');
    TestBed.configureTestingModule({
      imports: [CustomersComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    backend = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(CustomersComponent);
    fixture.detectChanges();
  });

  afterEach(() => backend.verify());

  it('lists customers and shows a dash for missing details', () => {
    flushList([ani]);
    const text = fixture.nativeElement.textContent;
    expect(text).toContain('Ani');
    expect(text).toContain('ani@example.com');
    expect(text).toContain('—');
  });

  it('refuses an invalid e-mail or phone number before sending anything', () => {
    flushList([]);
    const component = fixture.componentInstance;
    component.startEdit(null);
    component.form.patchValue({ name: 'Budi', email: 'not-an-email' });
    expect(component.form.invalid).toBeTrue();
    component.form.patchValue({ email: '', phone: 'call me' });
    expect(component.form.invalid).toBeTrue();
    component.form.patchValue({ phone: '+62 812 3456 7890' });
    expect(component.form.valid).toBeTrue();
  });

  it('creates a customer, sending empty fields as null, and reloads the list', () => {
    flushList([]);
    const component = fixture.componentInstance;
    component.startEdit(null);
    component.form.patchValue({ name: 'Budi' });
    component.save();
    const request = backend.expectOne((r) => r.url === '/api/customers' && r.method === 'POST');
    expect(request.request.body).toEqual({ name: 'Budi', email: null, phone: null, address: null });
    request.flush({ ...ani, id: 'c2', name: 'Budi' });
    flushList([ani]);
    expect(fixture.nativeElement.querySelector('.alert-success').textContent).toContain('Budi saved.');
    expect(component.editing()).toBeUndefined();
  });

  it('sends the loaded version with an edit and shows a conflict', () => {
    flushList([ani]);
    const component = fixture.componentInstance;
    component.startEdit(ani);
    component.form.patchValue({ phone: '0812' });
    component.save();
    const request = backend.expectOne('/api/customers/c1');
    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual({ name: 'Ani', email: 'ani@example.com', phone: '0812', address: null, version: 2 });
    request.flush(
      { status: 409, code: 'CONCURRENT_UPDATE', detail: 'Someone else changed this record in the meantime.' },
      { status: 409, statusText: 'Conflict' },
    );
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.alert-error').textContent).toContain('Someone else changed');
    expect(component.editing()).toEqual(ani);
  });
});
