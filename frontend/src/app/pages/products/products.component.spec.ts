import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { Product, Role } from '../../core/models';
import { signInAs } from '../../testing/session';
import { ProductsComponent } from './products.component';

describe('ProductsComponent', () => {
  let backend: HttpTestingController;
  const keyboard: Product = {
    id: 'p1', sku: 'KB-1', name: 'Keyboard', unitPrice: 649000, stockQuantity: 25, version: 4, updatedAt: '',
  };

  function open(role: Role): ComponentFixture<ProductsComponent> {
    localStorage.clear();
    signInAs(role);
    TestBed.configureTestingModule({
      imports: [ProductsComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    backend = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(ProductsComponent);
    fixture.detectChanges();
    backend.expectOne((r) => r.url === '/api/products').flush({
      content: [keyboard], page: 0, size: 20, totalElements: 1, totalPages: 1,
    });
    fixture.detectChanges();
    return fixture;
  }

  afterEach(() => backend.verify());

  it('lets staff read products but not change them', () => {
    const text = open('STAFF').nativeElement.textContent;
    expect(text).toContain('Keyboard');
    expect(text).not.toContain('New product');
    expect(text).not.toContain('Edit');
  });

  it('sends the loaded version with an edit, so an outdated edit is refused', () => {
    const fixture = open('ADMIN');
    expect(fixture.nativeElement.textContent).toContain('New product');
    fixture.componentInstance.startEdit(keyboard);
    fixture.componentInstance.form.patchValue({ unitPrice: 700000 });
    fixture.componentInstance.save();
    const request = backend.expectOne('/api/products/p1');
    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual({ name: 'Keyboard', unitPrice: 700000, version: 4 });
    request.flush(
      { status: 409, code: 'CONCURRENT_UPDATE', detail: 'Someone else changed this record in the meantime.' },
      { status: 409, statusText: 'Conflict' },
    );
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.alert-error').textContent).toContain('Someone else changed');
  });
});
