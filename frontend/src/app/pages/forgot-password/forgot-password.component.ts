import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { AuthService } from '../../core/auth.service';
import { errorMessage } from '../../core/errors';

/** Asks for a reset link. The answer never says whether the e-mail has an account. */
@Component({
  selector: 'app-forgot-password',
  imports: [ReactiveFormsModule, RouterLink],
  template: `
    <div class="auth-page">
      <div class="auth-card card">
        <h1>Forgot your password?</h1>
        @if (sentTo(); as email) {
          <div class="alert alert-success" role="status">
            If {{ email }} has an account, a link to choose a new password is on its way. It works once, for one hour.
          </div>
        } @else {
          <p class="muted">We will e-mail you a link to choose a new one.</p>
          @if (error()) {
            <div class="alert alert-error" role="alert">{{ error() }}</div>
          }
          <form [formGroup]="form" (ngSubmit)="submit()">
            <label>E-mail <input type="email" formControlName="email" autocomplete="email" /></label>
            <button type="submit" class="btn btn-primary btn-block" [disabled]="form.invalid || busy()">
              {{ busy() ? 'Please wait…' : 'Send link' }}
            </button>
          </form>
        }
        <p class="auth-switch"><a routerLink="/login">Back to sign in</a></p>
      </div>
    </div>
  `,
})
export class ForgotPasswordComponent {
  private readonly auth = inject(AuthService);
  private readonly fb = inject(FormBuilder).nonNullable;

  readonly busy = signal(false);
  readonly error = signal('');
  readonly sentTo = signal('');

  readonly form = this.fb.group({ email: ['', [Validators.required, Validators.email]] });

  submit(): void {
    const email = this.form.getRawValue().email.trim();
    this.busy.set(true);
    this.error.set('');
    this.auth.requestPasswordReset(email).subscribe({
      next: () => this.sentTo.set(email),
      error: (error) => {
        this.busy.set(false);
        this.error.set(errorMessage(error));
      },
    });
  }
}
