import { DatePipe } from '@angular/common';
import { Component, OnInit, inject, input, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';

import { AuthService } from '../../core/auth.service';
import { ApiService } from '../../core/api.service';
import { errorMessage } from '../../core/errors';
import { Invoice } from '../../core/models';
import { IdrPipe } from '../../shared/idr.pipe';
import { StatusBadgeComponent } from '../../shared/status-badge.component';

@Component({
  selector: 'app-invoice-detail',
  imports: [RouterLink, DatePipe, IdrPipe, StatusBadgeComponent],
  template: `
    <header class="page-header no-print">
      <a routerLink="/invoices" class="btn btn-ghost">Back to invoices</a>
      @if (invoice(); as inv) {
        <div class="actions">
          @if (confirming(); as action) {
            <span class="confirm-text">
              {{ action === 'delete' ? 'Delete this draft for good?' : 'Void this invoice and put the goods back in stock?' }}
            </span>
            <button type="button" class="btn btn-ghost" (click)="confirming.set(null)">Keep it</button>
            <button type="button" class="btn btn-danger" [disabled]="busy()"
                    (click)="action === 'delete' ? remove() : run('void')">{{ action === 'delete' ? 'Delete' : 'Void' }}</button>
          } @else {
            @switch (inv.status) {
              @case ('DRAFT') {
                <button type="button" class="btn btn-danger-ghost" (click)="confirming.set('delete')">Delete draft</button>
                <button type="button" class="btn btn-primary" [disabled]="busy()" (click)="run('issue')">Issue invoice</button>
              }
              @case ('ISSUED') {
                @if (auth.isAdmin()) {
                  <button type="button" class="btn btn-danger-ghost" (click)="confirming.set('void')">Void</button>
                }
                <button type="button" class="btn btn-primary" [disabled]="busy()" (click)="run('pay')">Mark as paid</button>
              }
            }
            <button type="button" class="btn btn-ghost" [disabled]="downloading()" (click)="downloadPdf(inv)">
              {{ downloading() ? 'Preparing PDF…' : 'Download PDF' }}
            </button>
            <button type="button" class="btn btn-ghost" (click)="print()">Print</button>
          }
        </div>
      }
    </header>

    @if (error()) {
      <div class="alert alert-error no-print">{{ error() }}</div>
    }

    @if (invoice(); as inv) {
      <article class="card invoice">
        <div class="invoice-head">
          <div>
            <h1>{{ inv.number ?? 'Draft invoice' }}</h1>
            <app-status-badge [status]="inv.status" [overdue]="inv.overdue" />
          </div>
          <div class="invoice-from">
            <strong>{{ auth.user()?.companyName }}</strong>
          </div>
        </div>

        <dl class="invoice-meta">
          <div><dt>Bill to</dt><dd>{{ inv.customer.name }}</dd></div>
          <div><dt>Issued</dt><dd>{{ inv.issueDate ? (inv.issueDate | date: 'd MMMM y') : 'Not issued yet' }}</dd></div>
          <div><dt>Due</dt><dd [class.text-danger]="inv.overdue">{{ inv.dueDate | date: 'd MMMM y' }}</dd></div>
          @if (inv.paidAt) {
            <div><dt>Paid</dt><dd>{{ inv.paidAt | date: 'd MMMM y, HH:mm' }}</dd></div>
          }
        </dl>

        <table class="table">
          <thead><tr><th>#</th><th>Description</th><th class="num">Qty</th><th class="num">Unit price</th><th class="num">Amount</th></tr></thead>
          <tbody>
            @for (line of inv.lines; track line.lineNo) {
              <tr>
                <td>{{ line.lineNo }}</td>
                <td>{{ line.description }}</td>
                <td class="num">{{ line.quantity }}</td>
                <td class="num">{{ line.unitPrice | idr }}</td>
                <td class="num">{{ line.lineTotal | idr }}</td>
              </tr>
            }
          </tbody>
        </table>

        <dl class="totals">
          <dt>Subtotal</dt><dd>{{ inv.subtotal | idr }}</dd>
          <dt>Tax ({{ inv.taxRate }}%)</dt><dd>{{ inv.taxAmount | idr }}</dd>
          <dt class="total">Total</dt><dd class="total">{{ inv.total | idr }}</dd>
        </dl>

        @if (inv.notes) {
          <p class="invoice-notes"><strong>Notes:</strong> {{ inv.notes }}</p>
        }
      </article>
    } @else if (!error()) {
      <p class="muted">Loading…</p>
    }
  `,
})
export class InvoiceDetailComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly router = inject(Router);
  readonly auth = inject(AuthService);

  readonly id = input.required<string>();
  readonly invoice = signal<Invoice | null>(null);
  readonly busy = signal(false);
  readonly confirming = signal<'delete' | 'void' | null>(null);
  readonly error = signal('');
  readonly downloading = signal(false);

  ngOnInit(): void {
    this.api.invoice(this.id()).subscribe({
      next: (invoice) => this.invoice.set(invoice),
      error: (error) => this.error.set(errorMessage(error)),
    });
  }

  run(action: 'issue' | 'pay' | 'void'): void {
    this.busy.set(true);
    this.error.set('');
    this.api.invoiceAction(this.id(), action).subscribe({
      next: (invoice) => {
        this.invoice.set(invoice);
        this.confirming.set(null);
        this.busy.set(false);
      },
      error: (error) => {
        this.error.set(errorMessage(error));
        this.confirming.set(null);
        this.busy.set(false);
      },
    });
  }

  remove(): void {
    this.busy.set(true);
    this.api.deleteInvoice(this.id()).subscribe({
      next: () => this.router.navigateByUrl('/invoices'),
      error: (error) => {
        this.error.set(errorMessage(error));
        this.busy.set(false);
      },
    });
  }

  print(): void {
    window.print();
  }

  /** Fetched through HttpClient (so an expired session is renewed first), then saved by the browser. */
  downloadPdf(invoice: Invoice): void {
    this.downloading.set(true);
    this.api.invoicePdf(invoice.id).subscribe({
      next: (pdf) => {
        this.downloading.set(false);
        const url = URL.createObjectURL(pdf);
        const link = document.createElement('a');
        link.href = url;
        link.download = (invoice.number ?? 'draft-' + invoice.id.slice(0, 8)) + '.pdf';
        link.click();
        URL.revokeObjectURL(url);
      },
      error: (error) => {
        this.downloading.set(false);
        this.error.set(errorMessage(error));
      },
    });
  }
}
