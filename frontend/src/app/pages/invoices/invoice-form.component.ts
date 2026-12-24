import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormArray, FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { startWith } from 'rxjs';

import { ApiService } from '../../core/api.service';
import { errorMessage } from '../../core/errors';
import { Customer, Product } from '../../core/models';
import { IdrPipe } from '../../shared/idr.pipe';

@Component({
  selector: 'app-invoice-form',
  imports: [ReactiveFormsModule, RouterLink, IdrPipe],
  template: `
    <header class="page-header">
      <h1>New invoice</h1>
      <a routerLink="/invoices" class="btn btn-ghost">Back to invoices</a>
    </header>

    @if (error()) {
      <div class="alert alert-error">{{ error() }}</div>
    }
    @if (loaded() && (!customers().length || !products().length)) {
      <div class="alert">
        An invoice needs at least one
        @if (!customers().length) { <a routerLink="/customers">customer</a> }
        @if (!customers().length && !products().length) { and one }
        @if (!products().length) { <a routerLink="/products">product</a> }.
      </div>
    }

    <form [formGroup]="form" (ngSubmit)="save()">
      <div class="card form-card">
        <div class="form-grid">
          <label>Customer
            <select formControlName="customerId">
              <option value="" disabled>Choose a customer</option>
              @for (c of customers(); track c.id) { <option [value]="c.id">{{ c.name }}</option> }
            </select>
          </label>
          <label>Due date <input type="date" formControlName="dueDate" /></label>
          <label>Tax rate (%) <input type="number" min="0" max="100" step="0.01" formControlName="taxRate" /></label>
          <label>Notes <input formControlName="notes" placeholder="Payment terms, PO number…" /></label>
        </div>
      </div>

      <div class="card table-card">
        <table class="table lines">
          <thead>
            <tr><th>Product</th><th class="num">Qty</th><th class="num">Unit price</th><th class="num">Line total</th><th></th></tr>
          </thead>
          <tbody formArrayName="lines">
            @for (line of lines.controls; track line; let i = $index) {
              <tr [formGroupName]="i">
                <td>
                  <select formControlName="productId" (change)="usePrice(i)" aria-label="Product">
                    <option value="" disabled>Choose a product</option>
                    @for (p of products(); track p.id) {
                      <option [value]="p.id">{{ p.sku }} · {{ p.name }} ({{ p.stockQuantity }} in stock)</option>
                    }
                  </select>
                </td>
                <td class="num"><input type="number" min="1" step="1" formControlName="quantity" aria-label="Quantity" /></td>
                <td class="num"><input type="number" min="0" step="0.01" formControlName="unitPrice" aria-label="Unit price" /></td>
                <td class="num">{{ lineTotal(i) | idr }}</td>
                <td class="row-actions">
                  <button type="button" class="btn btn-ghost btn-sm" [disabled]="lines.length === 1" (click)="lines.removeAt(i)"
                          aria-label="Remove line">Remove</button>
                </td>
              </tr>
            }
          </tbody>
        </table>
        <div class="table-footer">
          <button type="button" class="btn btn-ghost" (click)="addLine()">Add line</button>
          <dl class="totals">
            <dt>Subtotal</dt><dd>{{ totals().subtotal | idr }}</dd>
            <dt>Tax</dt><dd>{{ totals().tax | idr }}</dd>
            <dt class="total">Total</dt><dd class="total">{{ totals().total | idr }}</dd>
          </dl>
        </div>
      </div>

      <div class="form-actions">
        <button type="submit" class="btn btn-primary" [disabled]="form.invalid || busy()">Save draft</button>
        <span class="muted">Stock is only taken when the invoice is issued.</span>
      </div>
    </form>
  `,
})
export class InvoiceFormComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly router = inject(Router);
  private readonly fb = inject(FormBuilder).nonNullable;

  readonly customers = signal<Customer[]>([]);
  readonly products = signal<Product[]>([]);
  readonly loaded = signal(false);
  readonly busy = signal(false);
  readonly error = signal('');

  readonly form = this.fb.group({
    customerId: ['', Validators.required],
    dueDate: [inDays(14), Validators.required],
    taxRate: [11, [Validators.required, Validators.min(0), Validators.max(100)]],
    notes: [''],
    lines: this.fb.array([this.newLine()]),
  });

  private readonly value = toSignal(this.form.valueChanges.pipe(startWith(this.form.value)), {
    initialValue: this.form.value,
  });

  /** A preview only: the backend calculates the real amounts. */
  readonly totals = computed(() => {
    const value = this.value();
    const subtotal = (value.lines ?? []).reduce((sum, line) => sum + (line.quantity ?? 0) * (line.unitPrice ?? 0), 0);
    const tax = Math.round(subtotal * (value.taxRate ?? 0)) / 100;
    return { subtotal, tax, total: subtotal + tax };
  });

  get lines(): FormArray {
    return this.form.controls.lines;
  }

  ngOnInit(): void {
    // A small business has few enough of these to list them all in a drop-down.
    this.api.customers('', 0, 100).subscribe({
      next: (page) => this.customers.set(page.content),
      error: (error) => this.error.set(errorMessage(error)),
    });
    this.api.products('', 0, 100).subscribe({
      next: (page) => {
        this.products.set(page.content);
        this.loaded.set(true);
      },
      error: (error) => this.error.set(errorMessage(error)),
    });
  }

  addLine(): void {
    this.lines.push(this.newLine());
  }

  usePrice(index: number): void {
    const line = this.lines.at(index);
    const product = this.products().find((p) => p.id === line.value.productId);
    if (product) {
      line.patchValue({ unitPrice: product.unitPrice });
    }
  }

  lineTotal(index: number): number {
    const line = this.lines.at(index).value;
    return (line.quantity ?? 0) * (line.unitPrice ?? 0);
  }

  save(): void {
    const value = this.form.getRawValue();
    this.busy.set(true);
    this.error.set('');
    this.api
      .createInvoice({
        customerId: value.customerId,
        dueDate: value.dueDate,
        taxRate: value.taxRate,
        notes: value.notes || null,
        lines: value.lines.map((line) => ({ productId: line.productId, quantity: line.quantity, unitPrice: line.unitPrice })),
      })
      .subscribe({
        next: (invoice) => this.router.navigate(['/invoices', invoice.id]),
        error: (error) => {
          this.error.set(errorMessage(error));
          this.busy.set(false);
        },
      });
  }

  private newLine() {
    return this.fb.group({
      productId: ['', Validators.required],
      quantity: [1, [Validators.required, Validators.min(1)]],
      unitPrice: [0, [Validators.required, Validators.min(0)]],
    });
  }
}

function inDays(days: number): string {
  const date = new Date();
  date.setDate(date.getDate() + days);
  return date.toISOString().slice(0, 10);
}
