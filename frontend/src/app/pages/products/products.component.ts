import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';

import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { errorMessage } from '../../core/errors';
import { Page, Product } from '../../core/models';
import { IdrPipe } from '../../shared/idr.pipe';
import { PagerComponent } from '../../shared/pager.component';

@Component({
  selector: 'app-products',
  imports: [ReactiveFormsModule, FormsModule, IdrPipe, PagerComponent],
  template: `
    <header class="page-header">
      <h1>Products</h1>
      @if (auth.isAdmin()) {
        <button type="button" class="btn btn-primary" (click)="startCreate()">New product</button>
      }
    </header>

    @if (message()) {
      <div class="alert" [class.alert-error]="isError()" [class.alert-success]="!isError()">{{ message() }}</div>
    }

    @if (editing() !== undefined) {
      <form class="card form-card" [formGroup]="form" (ngSubmit)="save()">
        <h2>{{ editing() ? 'Edit ' + editing()!.sku : 'New product' }}</h2>
        <div class="form-grid">
          @if (!editing()) {
            <label>SKU <input formControlName="sku" placeholder="KB-001" /></label>
          }
          <label>Name <input formControlName="name" /></label>
          <label>Unit price (IDR) <input type="number" min="0" step="0.01" formControlName="unitPrice" /></label>
          @if (!editing()) {
            <label>Opening stock <input type="number" min="0" step="1" formControlName="initialStock" /></label>
          }
        </div>
        <div class="form-actions">
          <button type="submit" class="btn btn-primary" [disabled]="form.invalid">Save</button>
          <button type="button" class="btn btn-ghost" (click)="editing.set(undefined)">Cancel</button>
        </div>
      </form>
    }

    @if (adjusting(); as product) {
      <form class="card form-card" (ngSubmit)="saveAdjustment(product)">
        <h2>Adjust stock: {{ product.name }} ({{ product.stockQuantity }} in stock)</h2>
        <div class="form-grid">
          <label>Change <input type="number" step="1" name="change" [(ngModel)]="change" required />
            <small class="muted">Positive when goods arrive, negative for damage or loss.</small></label>
          <label>Reason <input name="reason" [(ngModel)]="reason" placeholder="Supplier delivery" /></label>
        </div>
        <div class="form-actions">
          <button type="submit" class="btn btn-primary" [disabled]="!change">Apply</button>
          <button type="button" class="btn btn-ghost" (click)="adjusting.set(null)">Cancel</button>
        </div>
      </form>
    }

    <div class="toolbar">
      <input type="search" placeholder="Search name or SKU" [(ngModel)]="search" (ngModelChange)="load(0)" aria-label="Search products" />
    </div>

    <div class="card table-card">
      <table class="table">
        <thead>
          <tr><th>SKU</th><th>Name</th><th class="num">Unit price</th><th class="num">In stock</th><th></th></tr>
        </thead>
        <tbody>
          @if (!page()) {
            <tr><td colspan="5" class="empty">Loading…</td></tr>
          }
          @for (p of page()?.content; track p.id) {
            <tr>
              <td class="mono">{{ p.sku }}</td>
              <td>{{ p.name }}</td>
              <td class="num">{{ p.unitPrice | idr }}</td>
              <td class="num" [class.text-danger]="p.stockQuantity <= 5">{{ p.stockQuantity }}</td>
              <td class="row-actions">
                @if (auth.isAdmin()) {
                  <button type="button" class="btn btn-ghost btn-sm" (click)="startEdit(p)">Edit</button>
                  <button type="button" class="btn btn-ghost btn-sm" (click)="startAdjust(p)">Stock</button>
                }
              </td>
            </tr>
          } @empty {
            @if (page()) {
              <tr><td colspan="5" class="empty">No products{{ search ? ' match "' + search + '"' : ' yet' }}.</td></tr>
            }
          }
        </tbody>
      </table>
    </div>
    <app-pager [page]="page()" (go)="load($event)" />
  `,
})
export class ProductsComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly fb = inject(FormBuilder).nonNullable;
  /** Products, prices and stock are changed by admins only; staff read them. */
  readonly auth = inject(AuthService);

  readonly page = signal<Page<Product> | null>(null);
  /** undefined: no form, null: creating, a product: editing it. */
  readonly editing = signal<Product | null | undefined>(undefined);
  readonly adjusting = signal<Product | null>(null);
  readonly message = signal('');
  readonly isError = signal(false);
  search = '';
  change = 0;
  reason = '';

  readonly form = this.fb.group({
    sku: ['', [Validators.required, Validators.pattern(/^[A-Za-z0-9._-]+$/)]],
    name: ['', Validators.required],
    unitPrice: [0, [Validators.required, Validators.min(0)]],
    initialStock: [0, [Validators.required, Validators.min(0)]],
  });

  ngOnInit(): void {
    this.load(0);
  }

  load(pageNumber: number): void {
    this.api.products(this.search, pageNumber).subscribe({
      next: (page) => this.page.set(page),
      error: (error) => this.show(errorMessage(error), true),
    });
  }

  startCreate(): void {
    this.adjusting.set(null);
    this.form.reset();
    this.form.controls.sku.enable();
    this.form.controls.initialStock.enable();
    this.editing.set(null);
  }

  startEdit(product: Product): void {
    this.adjusting.set(null);
    this.form.reset({ sku: product.sku, name: product.name, unitPrice: product.unitPrice, initialStock: 0 });
    this.form.controls.sku.disable();
    this.form.controls.initialStock.disable();
    this.editing.set(product);
  }

  startAdjust(product: Product): void {
    this.editing.set(undefined);
    this.change = 0;
    this.reason = '';
    this.adjusting.set(product);
  }

  save(): void {
    const current = this.editing();
    const value = this.form.getRawValue();
    const request = current
      ? this.api.updateProduct(current.id, { ...value, version: current.version })
      : this.api.createProduct(value);
    request.subscribe({
      next: (product) => {
        this.editing.set(undefined);
        this.show(`${product.name} saved.`, false);
        this.load(this.page()?.page ?? 0);
      },
      error: (error) => this.show(errorMessage(error), true),
    });
  }

  saveAdjustment(product: Product): void {
    this.api.adjustStock(product.id, this.change, this.reason).subscribe({
      next: (updated) => {
        this.adjusting.set(null);
        this.show(`${updated.name}: ${updated.stockQuantity} in stock now.`, false);
        this.load(this.page()?.page ?? 0);
      },
      error: (error) => this.show(errorMessage(error), true),
    });
  }

  private show(message: string, isError: boolean): void {
    this.message.set(message);
    this.isError.set(isError);
  }
}
