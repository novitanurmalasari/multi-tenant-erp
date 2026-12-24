import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';

import { AuthService } from '../../core/auth.service';
import { errorMessage } from '../../core/errors';

/** Changing the own password; every other session of the user ends. */
@Component({
  selector: 'app-change-password',
  imports: [ReactiveFormsModule],
  template: `
    <div class="auth-page">
      <div class="auth-card card">
        <h1>Change password</h1>
        <p class="muted">Other devices where you are signed in will be signed out.</p>

        @if (error()) {
          <div class="alert alert-error" role="alert">{{ error() }}</div>
        }

        <form [formGroup]="form" (ngSubmit)="submit()">
          <label>
            Current password
            <input type="password" formControlName="currentPassword" autocomplete="current-password" />
          </label>
          <label>
            New password
            <input type="password" formControlName="newPassword" autocomplete="new-password" />
            <small class="muted">At least 8 characters.</small>
          </label>
          <label>
            Repeat new password
            <input type="password" formControlName="repeat" autocomplete="new-password" />
          </label>
          <button type="submit" class="btn btn-primary btn-block" [disabled]="busy()">
            {{ busy() ? 'Please wait…' : 'Save password' }}
          </button>
        </form>

        <p class="auth-switch">
          <button type="button" class="link" (click)="back()">Back</button>
        </p>
      </div>
    </div>
  `,
})
export class ChangePasswordComponent {
  readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly fb = inject(FormBuilder).nonNullable;

  readonly busy = signal(false);
  readonly error = signal('');

  readonly form = this.fb.group({
    currentPassword: ['', Validators.required],
    newPassword: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(72)]],
    repeat: ['', Validators.required],
  });

  submit(): void {
    const value = this.form.getRawValue();
    if (this.form.invalid) {
      this.error.set('Fill in every field; the new password needs at least 8 characters.');
      return;
    }
    if (value.newPassword !== value.repeat) {
      this.error.set('The two new passwords are not the same.');
      return;
    }
    this.busy.set(true);
    this.error.set('');
    this.auth.changePassword(value.currentPassword, value.newPassword).subscribe({
      next: () => this.router.navigateByUrl(this.auth.homeUrl()),
      error: (error) => {
        this.error.set(errorMessage(error));
        this.busy.set(false);
      },
    });
  }

  back(): void {
    this.router.navigateByUrl(this.auth.homeUrl());
  }
}
