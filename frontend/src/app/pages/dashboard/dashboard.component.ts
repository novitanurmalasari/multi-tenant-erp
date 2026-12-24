import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { AuthService } from '../../core/auth.service';

import { ApiService } from '../../core/api.service';
import { errorMessage } from '../../core/errors';
import { Dashboard } from '../../core/models';
import { IconComponent } from '../../shared/icon.component';
import { IdrPipe } from '../../shared/idr.pipe';

@Component({
  selector: 'app-dashboard',
  imports: [RouterLink, IdrPipe, IconComponent],
  template: `
    <header class="page-header">
      <div>
        <h1>{{ greeting() }}, {{ firstName() }}</h1>
        <p class="page-sub">Here is how {{ auth.user()?.companyName }} is doing today.</p>
      </div>
      <a routerLink="/invoices/new" class="btn btn-primary"><app-icon name="plus" />New invoice</a>
    </header>

    @if (error()) {
      <div class="alert alert-error">{{ error() }}</div>
    }

    @if (data(); as d) {
      <section class="stats">
        <div class="stat card">
          <span class="stat-label">Paid this month</span>
          <span class="stat-value">{{ d.paidThisMonth | idr }}</span>
        </div>
        <div class="stat card">
          <span class="stat-label">Outstanding (issued)</span>
          <span class="stat-value">{{ d.invoices.ISSUED.amount | idr }}</span>
          <span class="stat-sub">{{ d.invoices.ISSUED.count }} invoices</span>
        </div>
        <a class="stat card" [class.stat-warning]="d.overdueInvoices > 0" routerLink="/invoices" [queryParams]="{ status: 'ISSUED' }">
          <span class="stat-label">Overdue</span>
          <span class="stat-value">{{ d.overdueInvoices }}</span>
          <span class="stat-sub">past their due date</span>
        </a>
        <a class="stat card" routerLink="/invoices" [queryParams]="{ status: 'DRAFT' }">
          <span class="stat-label">Drafts</span>
          <span class="stat-value">{{ d.invoices.DRAFT.count }}</span>
          <span class="stat-sub">not issued yet</span>
        </a>
      </section>

      <section class="grid-2">
        <div class="card">
          <h2>Low stock</h2>
          @if (d.lowStock.length) {
            <table class="table">
              <thead><tr><th>SKU</th><th>Product</th><th class="num">In stock</th></tr></thead>
              <tbody>
                @for (p of d.lowStock; track p.id) {
                  <tr>
                    <td class="mono">{{ p.sku }}</td>
                    <td>{{ p.name }}</td>
                    <td class="num" [class.text-danger]="p.stockQuantity === 0">{{ p.stockQuantity }}</td>
                  </tr>
                }
              </tbody>
            </table>
          } @else {
            <p class="muted">Every product has more than 5 in stock.</p>
          }
        </div>
        <div class="card">
          <h2>At a glance</h2>
          <dl class="facts">
            <dt>Products</dt><dd><a routerLink="/products">{{ d.products }}</a></dd>
            <dt>Customers</dt><dd><a routerLink="/customers">{{ d.customers }}</a></dd>
            <dt>Paid invoices</dt><dd>{{ d.invoices.PAID.count }} · {{ d.invoices.PAID.amount | idr }}</dd>
            <dt>Voided invoices</dt><dd>{{ d.invoices.VOID.count }}</dd>
          </dl>
        </div>
      </section>
    } @else if (!error()) {
      <p class="muted">Loading…</p>
    }
  `,
})
export class DashboardComponent implements OnInit {
  private readonly api = inject(ApiService);
  readonly auth = inject(AuthService);
  readonly data = signal<Dashboard | null>(null);
  readonly error = signal('');

  readonly firstName = () => (this.auth.user()?.fullName ?? '').split(' ')[0];

  greeting(now = new Date()): string {
    const hour = now.getHours();
    return hour < 12 ? 'Good morning' : hour < 18 ? 'Good afternoon' : 'Good evening';
  }

  ngOnInit(): void {
    this.api.dashboard().subscribe({
      next: (data) => this.data.set(data),
      error: (error) => this.error.set(errorMessage(error)),
    });
  }
}
