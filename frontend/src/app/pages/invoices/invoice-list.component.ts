import { DatePipe } from '@angular/common';
import { Component, OnInit, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { ApiService } from '../../core/api.service';
import { errorMessage } from '../../core/errors';
import { InvoiceStatus, InvoiceSummary, Page } from '../../core/models';
import { IconComponent, initials } from '../../shared/icon.component';
import { IdrPipe } from '../../shared/idr.pipe';
import { PagerComponent } from '../../shared/pager.component';
import { StatusBadgeComponent } from '../../shared/status-badge.component';

const DAY = 24 * 60 * 60 * 1000;

@Component({
  selector: 'app-invoice-list',
  imports: [FormsModule, RouterLink, DatePipe, IdrPipe, PagerComponent, StatusBadgeComponent, IconComponent],
  template: `
    <header class="page-header">
      <div>
        <h1>Invoices</h1>
        <p class="page-sub">Bills you send to customers. Open one to issue it, record a payment or download the PDF.</p>
      </div>
      <a routerLink="/invoices/new" class="btn btn-primary"><app-icon name="plus" />New invoice</a>
    </header>

    @if (error()) {
      <div class="alert alert-error">{{ error() }}</div>
    }

    <div class="toolbar">
      <div class="tabs" role="tablist">
        @for (s of statuses; track s.value) {
          <button type="button" role="tab" [class.active]="filter === s.value" [attr.aria-selected]="filter === s.value"
                  (click)="filter = s.value; load(0)">{{ s.label }}</button>
        }
      </div>
      <input type="search" placeholder="Search number or customer" [(ngModel)]="search" (ngModelChange)="load(0)" aria-label="Search invoices" />
    </div>

    <div class="card table-card">
      <table class="table table-hover invoice-table">
        <thead>
          <tr><th>Customer &amp; number</th><th>Issued</th><th>Due</th><th>Status</th><th class="num">Total</th><th class="chev-col"></th></tr>
        </thead>
        <tbody>
          @if (!page()) {
            <tr><td colspan="6" class="empty">Loading…</td></tr>
          }
          @for (i of page()?.content; track i.id) {
            <tr [routerLink]="['/invoices', i.id]" tabindex="0" [class.row-late]="i.overdue">
              <td class="party-col">
                <div class="party">
                  <span class="avatar avatar-sm">{{ initialsOf(i.customer.name) }}</span>
                  <div class="party-text">
                    <strong>{{ i.customer.name }}</strong>
                    <a class="mono doc-no" [routerLink]="['/invoices', i.id]">{{ i.number ?? 'Draft' }}</a>
                  </div>
                </div>
              </td>
              <td class="nowrap issued-col">{{ i.issueDate ? (i.issueDate | date: 'd MMM y') : '—' }}</td>
              <td class="nowrap due-col" [class.text-danger]="i.overdue">
                {{ i.dueDate | date: 'd MMM y' }}
                @if (dueHint(i); as hint) {
                  <small class="due-hint">{{ hint }}</small>
                }
              </td>
              <td class="status-col"><app-status-badge [status]="i.status" [overdue]="i.overdue" /></td>
              <td class="num amount">{{ i.total | idr }}</td>
              <td class="chev-col"><app-icon name="chevron" /></td>
            </tr>
          } @empty {
            @if (page()) {
              <tr><td colspan="6" class="empty">No invoices here yet.</td></tr>
            }
          }
        </tbody>
      </table>
    </div>
    <app-pager [page]="page()" (go)="load($event)" />
  `,
})
export class InvoiceListComponent implements OnInit {
  private readonly api = inject(ApiService);
  readonly initialsOf = initials;

  /** From the query string, e.g. /invoices?status=ISSUED (the dashboard links here). */
  readonly status = input<InvoiceStatus | ''>('');
  readonly page = signal<Page<InvoiceSummary> | null>(null);
  readonly error = signal('');
  readonly statuses: { value: InvoiceStatus | ''; label: string }[] = [
    { value: '', label: 'All' },
    { value: 'DRAFT', label: 'Draft' },
    { value: 'ISSUED', label: 'Issued' },
    { value: 'PAID', label: 'Paid' },
    { value: 'VOID', label: 'Void' },
  ];
  filter: InvoiceStatus | '' = '';
  search = '';

  ngOnInit(): void {
    this.filter = this.status() ?? '';
    this.load(0);
  }

  load(pageNumber: number): void {
    this.api.invoices(this.filter, this.search, pageNumber).subscribe({
      next: (page) => this.page.set(page),
      error: (error) => this.error.set(errorMessage(error)),
    });
  }

  /** Plain words for an unpaid invoice's due date: "3 days late", "due today", "in 14 days". */
  dueHint(invoice: InvoiceSummary, today = new Date()): string {
    if (invoice.status !== 'ISSUED') {
      return '';
    }
    const [y, m, d] = invoice.dueDate.split('-').map(Number);
    const days = Math.round((new Date(y!, m! - 1, d!).getTime() - new Date(today.getFullYear(), today.getMonth(), today.getDate()).getTime()) / DAY);
    if (days < 0) {
      return days === -1 ? '1 day late' : `${-days} days late`;
    }
    if (days === 0) {
      return 'due today';
    }
    return days === 1 ? 'due tomorrow' : `in ${days} days`;
  }
}
