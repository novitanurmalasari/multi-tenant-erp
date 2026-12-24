import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';

import { ApiService } from '../../core/api.service';
import { errorMessage } from '../../core/errors';
import { Customer, Page } from '../../core/models';
import { PagerComponent } from '../../shared/pager.component';

@Component({
  selector: 'app-customers',
  imports: [ReactiveFormsModule, FormsModule, PagerComponent],
  template: `
    <header class="page-header">
      <h1>Customers</h1>
      <button type="button" class="btn btn-primary" (click)="startEdit(null)">New customer</button>
    </header>

    @if (message()) {
      <div class="alert" [class.alert-error]="isError()" [class.alert-success]="!isError()">{{ message() }}</div>
    }

    @if (editing() !== undefined) {
      <form class="card form-card" [formGroup]="form" (ngSubmit)="save()">
        <h2>{{ editing() ? 'Edit ' + editing()!.name : 'New customer' }}</h2>
        <div class="form-grid">
          <label>Name <input formControlName="name" /></label>
          <label>E-mail <input type="email" formControlName="email" /></label>
          <label>Phone <input type="tel" formControlName="phone" placeholder="+62 812 3456 7890" /></label>
          <label class="span-2">Address <textarea rows="2" formControlName="address"></textarea></label>
        </div>
        <div class="form-actions">
          <button type="submit" class="btn btn-primary" [disabled]="form.invalid">Save</button>
          <button type="button" class="btn btn-ghost" (click)="editing.set(undefined)">Cancel</button>
        </div>
      </form>
    }

    <div class="toolbar">
      <input type="search" placeholder="Search name or e-mail" [(ngModel)]="search" (ngModelChange)="load(0)" aria-label="Search customers" />
    </div>

    <div class="card table-card">
      <table class="table">
        <thead><tr><th>Name</th><th>E-mail</th><th>Phone</th><th></th></tr></thead>
        <tbody>
          @if (!page()) {
            <tr><td colspan="4" class="empty">Loading…</td></tr>
          }
          @for (c of page()?.content; track c.id) {
            <tr>
              <td>{{ c.name }}</td>
              <td>{{ c.email ?? '—' }}</td>
              <td>{{ c.phone ?? '—' }}</td>
              <td class="row-actions"><button type="button" class="btn btn-ghost btn-sm" (click)="startEdit(c)">Edit</button></td>
            </tr>
          } @empty {
            @if (page()) {
              <tr><td colspan="4" class="empty">No customers{{ search ? ' match "' + search + '"' : ' yet' }}.</td></tr>
            }
          }
        </tbody>
      </table>
    </div>
    <app-pager [page]="page()" (go)="load($event)" />
  `,
})
export class CustomersComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly fb = inject(FormBuilder);

  readonly page = signal<Page<Customer> | null>(null);
  readonly editing = signal<Customer | null | undefined>(undefined);
  readonly message = signal('');
  readonly isError = signal(false);
  search = '';

  readonly form = this.fb.group({
    name: ['', Validators.required],
    email: ['', Validators.email],
    phone: ['', Validators.pattern(/^[+0-9 ()-]*$/)],
    address: [''],
  });

  ngOnInit(): void {
    this.load(0);
  }

  load(pageNumber: number): void {
    this.api.customers(this.search, pageNumber).subscribe({
      next: (page) => this.page.set(page),
      error: (error) => this.show(errorMessage(error), true),
    });
  }

  startEdit(customer: Customer | null): void {
    this.form.reset({
      name: customer?.name ?? '',
      email: customer?.email ?? '',
      phone: customer?.phone ?? '',
      address: customer?.address ?? '',
    });
    this.editing.set(customer);
  }

  save(): void {
    const value = this.form.getRawValue();
    const input = {
      name: value.name ?? '',
      email: value.email || null,
      phone: value.phone || null,
      address: value.address || null,
    };
    const current = this.editing();
    const request = current
      ? this.api.updateCustomer(current.id, { ...input, version: current.version })
      : this.api.createCustomer(input);
    request.subscribe({
      next: (customer) => {
        this.editing.set(undefined);
        this.show(`${customer.name} saved.`, false);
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
