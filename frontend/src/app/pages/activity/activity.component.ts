import { DatePipe } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { errorMessage } from '../../core/errors';
import { AuditEvent } from '../../core/models';

/** The audit log: the company's for an admin, every company's for the platform admin. */
@Component({
  selector: 'app-activity',
  imports: [DatePipe, FormsModule],
  template: `
    <header class="page-header">
      <h1>Activity</h1>
      <button type="button" class="btn btn-ghost" (click)="load()">Refresh</button>
    </header>
    <p class="muted">
      Who did what and when: sign-ins, user and company changes, price and stock changes, voided invoices.
      Entries cannot be edited or deleted.
    </p>

    @if (error()) {
      <div class="alert alert-error" role="alert">{{ error() }}</div>
    }

    <div class="toolbar">
      <input type="search" placeholder="Filter by action, person or detail" [(ngModel)]="filter"
             aria-label="Filter activity" />
    </div>

    <div class="card table-card">
      <table class="table">
        <thead>
          <tr>
            <th>When</th>
            @if (platform) { <th>Company</th> }
            <th>Who</th><th>Action</th><th>Detail</th><th>Address</th>
          </tr>
        </thead>
        <tbody>
          @for (e of visible(); track $index) {
            <tr>
              <td class="nowrap">{{ e.occurredAt | date: 'medium' }}</td>
              @if (platform) { <td>{{ e.companyName ?? '–' }}</td> }
              <td>{{ e.actorName ?? '–' }}</td>
              <td><span class="badge" [class]="badgeFor(e.action)">{{ label(e.action) }}</span></td>
              <td>{{ e.target }}</td>
              <td class="mono small">{{ e.ip }}</td>
            </tr>
          } @empty {
            <tr><td [attr.colspan]="platform ? 6 : 5" class="empty">{{ loaded() || error() ? 'No activity' + (filter ? ' matches' : ' yet') + '.' : 'Loading…' }}</td></tr>
          }
        </tbody>
      </table>
    </div>
  `,
})
export class ActivityComponent implements OnInit {
  private readonly api = inject(ApiService);
  readonly platform = inject(AuthService).isPlatformAdmin();

  readonly events = signal<AuditEvent[]>([]);
  readonly loaded = signal(false);
  readonly error = signal('');
  private readonly filterText = signal('');

  get filter(): string {
    return this.filterText();
  }

  set filter(value: string) {
    this.filterText.set(value);
  }

  readonly visible = computed(() => {
    const needle = this.filterText().trim().toLowerCase();
    if (!needle) {
      return this.events();
    }
    return this.events().filter((e) =>
      [e.action, e.actorName, e.target, e.companyName].some((v) => v?.toLowerCase().includes(needle)),
    );
  });

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.api.audit(this.platform).subscribe({
      next: (events) => {
        this.events.set(events);
        this.loaded.set(true);
      },
      error: (error) => this.error.set(errorMessage(error)),
    });
  }

  label(action: string): string {
    return action.charAt(0) + action.slice(1).toLowerCase().replaceAll('_', ' ');
  }

  badgeFor(action: string): string {
    if (/FAILED|BLOCKED|DELETED|SUSPENDED|DEACTIVATED|VOIDED|REUSED/.test(action)) {
      return 'badge-overdue';
    }
    return /SUCCEEDED|ONBOARDED|REGISTERED|ACTIVATED|ADDED/.test(action) ? 'badge-paid' : 'badge-draft';
  }
}
