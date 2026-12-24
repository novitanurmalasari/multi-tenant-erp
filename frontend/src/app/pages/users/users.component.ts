import { DatePipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';

import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { errorMessage } from '../../core/errors';
import { CompanyUser, Role } from '../../core/models';

/**
 * Company admins invite colleagues, change their role, send reset links and deactivate them.
 * Passwords are only ever chosen by the users themselves, through a link sent by e-mail.
 */
@Component({
  selector: 'app-users',
  imports: [ReactiveFormsModule, DatePipe],
  template: `
    <header class="page-header">
      <h1>Users</h1>
      <button type="button" class="btn btn-primary" (click)="adding.set(true)">Add user</button>
    </header>

    @if (message()) {
      <div class="alert" [class.alert-error]="isError()" [class.alert-success]="!isError()">{{ message() }}</div>
    }

    @if (adding()) {
      <form class="card form-card" [formGroup]="form" (ngSubmit)="invite()">
        <h2>Add a user</h2>
        <p class="muted">They receive an e-mail with a link to choose their own password.</p>
        <div class="form-grid">
          <label>Full name <input formControlName="fullName" autocomplete="off" /></label>
          <label>E-mail <input type="email" formControlName="email" autocomplete="off" /></label>
          <label>
            Role
            <select formControlName="role">
              <option value="STAFF">Staff: customers and invoices</option>
              <option value="ADMIN">Admin: everything, including users and prices</option>
            </select>
          </label>
        </div>
        <div class="form-actions">
          <button type="submit" class="btn btn-primary" [disabled]="form.invalid || busy()">Send invitation</button>
          <button type="button" class="btn btn-ghost" (click)="adding.set(false)">Cancel</button>
        </div>
      </form>
    }

    <div class="card table-card">
      <table class="table">
        <thead>
          <tr><th>Name</th><th>E-mail</th><th>Role</th><th>Status</th><th>Added</th><th></th></tr>
        </thead>
        <tbody>
          @for (u of users(); track u.id) {
            <tr [class.row-muted]="!u.active">
              <td>{{ u.fullName }}</td>
              <td>{{ u.email }}</td>
              <td>{{ u.role === 'ADMIN' ? 'Admin' : 'Staff' }}</td>
              <td>
                @if (!u.active) {
                  <span class="badge badge-void">Deactivated</span>
                } @else if (u.invited) {
                  <span class="badge badge-draft">Invited</span>
                } @else {
                  <span class="badge badge-paid">Active</span>
                }
              </td>
              <td>{{ u.createdAt | date: 'mediumDate' }}</td>
              <td class="row-actions">
                @if (u.id === me()) {
                  <span class="muted">You</span>
                } @else if (confirming() === u.id) {
                  <span class="confirm-text">Deactivate and sign out now?</span>
                  <button type="button" class="btn btn-danger btn-sm" (click)="update(u, { active: false })">Deactivate</button>
                  <button type="button" class="btn btn-ghost btn-sm" (click)="confirming.set(null)">Cancel</button>
                } @else {
                  <button type="button" class="btn btn-ghost btn-sm"
                          (click)="update(u, { role: u.role === 'ADMIN' ? 'STAFF' : 'ADMIN' })">
                    Make {{ u.role === 'ADMIN' ? 'staff' : 'admin' }}
                  </button>
                  @if (u.invited) {
                    <button type="button" class="btn btn-ghost btn-sm" (click)="resend(u)">Resend invitation</button>
                  } @else if (u.active) {
                    <button type="button" class="btn btn-ghost btn-sm" (click)="reset(u)">Send reset link</button>
                  }
                  @if (u.active) {
                    <button type="button" class="btn btn-danger-ghost btn-sm" (click)="confirming.set(u.id)">Deactivate</button>
                  } @else {
                    <button type="button" class="btn btn-ghost btn-sm" (click)="update(u, { active: true })">Reactivate</button>
                  }
                }
              </td>
            </tr>
          } @empty {
            <tr><td colspan="6" class="empty">Loading…</td></tr>
          }
        </tbody>
      </table>
    </div>
  `,
})
export class UsersComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly auth = inject(AuthService);
  private readonly fb = inject(FormBuilder).nonNullable;

  readonly users = signal<CompanyUser[]>([]);
  readonly adding = signal(false);
  readonly busy = signal(false);
  readonly confirming = signal<string | null>(null);
  readonly message = signal('');
  readonly isError = signal(false);
  readonly me = () => this.auth.user()?.id;

  readonly form = this.fb.group({
    fullName: ['', Validators.required],
    email: ['', [Validators.required, Validators.email]],
    role: ['STAFF' as Role, Validators.required],
  });

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.api.users().subscribe({
      next: (users) => this.users.set(users),
      error: (error) => this.show(errorMessage(error), true),
    });
  }

  invite(): void {
    this.busy.set(true);
    this.api.inviteUser(this.form.getRawValue()).subscribe({
      next: (user) => {
        this.busy.set(false);
        this.adding.set(false);
        this.form.reset({ fullName: '', email: '', role: 'STAFF' });
        this.show(`Invitation sent to ${user.email}. The link works for 72 hours.`, false);
        this.load();
      },
      error: (error) => {
        this.busy.set(false);
        this.show(errorMessage(error), true);
      },
    });
  }

  update(user: CompanyUser, change: { role?: Role; active?: boolean }): void {
    this.confirming.set(null);
    this.api.updateUser(user.id, change).subscribe({
      next: (updated) => {
        this.show(`${updated.fullName} updated. Their current sessions have ended.`, false);
        this.load();
      },
      error: (error) => this.show(errorMessage(error), true),
    });
  }

  resend(user: CompanyUser): void {
    this.api.resendInvitation(user.id).subscribe({
      next: () => this.show(`A new invitation was sent to ${user.email}. The earlier link no longer works.`, false),
      error: (error) => this.show(errorMessage(error), true),
    });
  }

  /** The colleague chooses the new password; until then their current one keeps working. */
  reset(user: CompanyUser): void {
    this.api.sendPasswordReset(user.id).subscribe({
      next: () => this.show(`A link to choose a new password was sent to ${user.email}.`, false),
      error: (error) => this.show(errorMessage(error), true),
    });
  }

  private show(message: string, isError: boolean): void {
    this.message.set(message);
    this.isError.set(isError);
  }
}
