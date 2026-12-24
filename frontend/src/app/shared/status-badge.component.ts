import { Component, input } from '@angular/core';

import { InvoiceStatus } from '../core/models';

@Component({
  selector: 'app-status-badge',
  template: `<span class="badge" [class]="'badge badge-' + (overdue() ? 'overdue' : status().toLowerCase())">{{ label() }}</span>`,
})
export class StatusBadgeComponent {
  readonly status = input.required<InvoiceStatus>();
  readonly overdue = input(false);

  label(): string {
    if (this.overdue()) {
      return 'Overdue';
    }
    return { DRAFT: 'Draft', ISSUED: 'Issued', PAID: 'Paid', VOID: 'Void' }[this.status()];
  }
}
