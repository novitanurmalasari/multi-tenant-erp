import { DatePipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';

import { ApiService } from '../../core/api.service';
import { errorMessage } from '../../core/errors';
import { Company } from '../../core/models';

/**
 * The platform admin's page: every company with its schema and migration state; onboarding,
 * suspending and deleting. It shows no business data: the platform admin cannot read it.
 */
@Component({
  selector: 'app-platform',
  imports: [ReactiveFormsModule, FormsModule, DatePipe],
  template: `
    <header class="page-header">
      <h1>Companies</h1>
      <button type="button" class="btn btn-primary" (click)="onboarding.set(true)">Onboard company</button>
    </header>

    @if (message()) {
      <div class="alert" [class.alert-error]="isError()" [class.alert-success]="!isError()">{{ message() }}</div>
    }

    @if (onboarding()) {
      <form class="card form-card" [formGroup]="form" (ngSubmit)="onboard()">
        <h2>Onboard a company</h2>
        <p class="muted">
          Creates the company's own database schema with every table, and invites its first admin by e-mail.
        </p>
        <div class="form-grid">
          <label>Company name <input formControlName="companyName" autocomplete="off" /></label>
          <label>Admin's full name <input formControlName="adminName" autocomplete="off" /></label>
          <label>Admin's e-mail <input type="email" formControlName="adminEmail" autocomplete="off" /></label>
        </div>
        <div class="form-actions">
          <button type="submit" class="btn btn-primary" [disabled]="form.invalid || busy()">
            {{ busy() ? 'Creating schema…' : 'Create company' }}
          </button>
          <button type="button" class="btn btn-ghost" (click)="onboarding.set(false)">Cancel</button>
        </div>
      </form>
    }

    @if (deleting(); as company) {
      <form class="card form-card danger-card" (ngSubmit)="remove(company)">
        <h2>Delete {{ company.name }} for good?</h2>
        <p>
          This drops schema <span class="mono">{{ company.schemaName }}</span> with all products, customers and
          invoices, and removes its {{ company.users }} user(s). Make a backup first
          (<span class="mono">pg_dump -n {{ company.schemaName }}</span>). It cannot be undone.
        </p>
        <label>Type the company name to confirm
          <input name="confirmName" [(ngModel)]="confirmName" autocomplete="off" />
        </label>
        <div class="form-actions">
          <button type="submit" class="btn btn-danger" [disabled]="confirmName !== company.name || busy()">Delete company</button>
          <button type="button" class="btn btn-ghost" (click)="deleting.set(null)">Cancel</button>
        </div>
      </form>
    }

    <div class="card table-card">
      <table class="table">
        <thead>
          <tr>
            <th>Company</th><th>Schema</th><th>Status</th><th class="num">Users</th>
            <th>Migrations</th><th>Created</th><th></th>
          </tr>
        </thead>
        <tbody>
          @for (c of companies(); track c.id) {
            <tr [class.row-muted]="c.status === 'SUSPENDED'">
              <td>{{ c.name }}</td>
              <td class="mono small">{{ c.schemaName }}</td>
              <td>
                @if (c.status === 'ACTIVE') {
                  <span class="badge badge-paid">Active</span>
                } @else {
                  <span class="badge badge-overdue">Suspended</span>
                }
              </td>
              <td class="num">{{ c.users }}</td>
              <td>
                V{{ c.schemaVersion ?? '–' }}
                @if (c.pendingMigrations > 0) {
                  <span class="badge badge-overdue">{{ c.pendingMigrations }} pending</span>
                } @else {
                  <span class="muted small">up to date</span>
                }
              </td>
              <td>{{ c.createdAt | date: 'mediumDate' }}</td>
              <td class="row-actions">
                @if (c.status === 'ACTIVE') {
                  <button type="button" class="btn btn-danger-ghost btn-sm" (click)="setStatus(c, 'suspend')">Suspend</button>
                } @else {
                  <button type="button" class="btn btn-ghost btn-sm" (click)="setStatus(c, 'activate')">Activate</button>
                  <button type="button" class="btn btn-danger-ghost btn-sm" (click)="startDelete(c)">Delete</button>
                }
              </td>
            </tr>
          } @empty {
            <tr><td colspan="7" class="empty">{{ loaded() ? 'No companies yet.' : 'Loading…' }}</td></tr>
          }
        </tbody>
      </table>
    </div>
    <p class="muted small">A company can only be deleted after it has been suspended.</p>
  `,
})
export class PlatformComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly fb = inject(FormBuilder).nonNullable;

  readonly companies = signal<Company[]>([]);
  readonly loaded = signal(false);
  readonly onboarding = signal(false);
  readonly deleting = signal<Company | null>(null);
  readonly busy = signal(false);
  readonly message = signal('');
  readonly isError = signal(false);
  confirmName = '';

  readonly form = this.fb.group({
    companyName: ['', Validators.required],
    adminName: ['', Validators.required],
    adminEmail: ['', [Validators.required, Validators.email]],
  });

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.api.companies().subscribe({
      next: (companies) => {
        this.companies.set(companies);
        this.loaded.set(true);
      },
      error: (error) => {
        this.loaded.set(true);
        this.show(errorMessage(error), true);
      },
    });
  }

  onboard(): void {
    this.busy.set(true);
    this.api.onboardCompany(this.form.getRawValue()).subscribe({
      next: (result) => {
        this.busy.set(false);
        this.onboarding.set(false);
        this.form.reset();
        this.show(
          `${result.company.name} is ready. ${result.adminEmail} has been sent an invitation to choose a password.`,
          false,
        );
        this.load();
      },
      error: (error) => {
        this.busy.set(false);
        this.show(errorMessage(error), true);
      },
    });
  }

  setStatus(company: Company, action: 'suspend' | 'activate'): void {
    this.api.setCompanyStatus(company.id, action).subscribe({
      next: (updated) => {
        this.show(
          action === 'suspend'
            ? `${updated.name} is suspended: its users are signed out and cannot sign in.`
            : `${updated.name} is active again.`,
          false,
        );
        this.load();
      },
      error: (error) => this.show(errorMessage(error), true),
    });
  }

  startDelete(company: Company): void {
    this.confirmName = '';
    this.deleting.set(company);
  }

  remove(company: Company): void {
    this.busy.set(true);
    this.api.deleteCompany(company.id).subscribe({
      next: () => {
        this.busy.set(false);
        this.deleting.set(null);
        this.show(`${company.name} and its schema have been deleted.`, false);
        this.load();
      },
      error: (error) => {
        this.busy.set(false);
        this.show(errorMessage(error), true);
      },
    });
  }

  private show(message: string, isError: boolean): void {
    this.message.set(message);
    this.isError.set(isError);
  }
}
