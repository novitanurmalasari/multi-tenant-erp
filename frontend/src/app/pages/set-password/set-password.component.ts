import { Location } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';

import { AuthService } from '../../core/auth.service';
import { errorMessage } from '../../core/errors';
import { LinkInfo } from '../../core/models';

/**
 * Opened from an invitation or password reset e-mail: /set-password#<token>. The token is in
 * the fragment, which the browser never sends to a server, and is removed from the address bar
 * at once, so it does not stay in the history.
 */
@Component({
  selector: 'app-set-password',
  imports: [ReactiveFormsModule, RouterLink],
  template: `
    <div class="auth-page">
      <div class="auth-card card">
        @if (invalid()) {
          <h1>This link no longer works</h1>
          <p class="muted">It has expired or was already used. Each link works once.</p>
          <p class="auth-switch"><a routerLink="/forgot-password">Send me a new link</a></p>
        } @else {
          @if (link(); as info) {
          <h1>{{ info.purpose === 'INVITATION' ? 'Welcome, ' + info.fullName : 'Choose a new password' }}</h1>
          <p class="muted">
            @if (info.purpose === 'INVITATION') {
              You were invited to <strong>{{ info.companyName }}</strong>. Choose a password for {{ info.email }}.
            } @else {
              For {{ info.email }}. You will be signed out on other devices.
            }
          </p>

          @if (error()) {
            <div class="alert alert-error" role="alert">{{ error() }}</div>
          }

          <form [formGroup]="form" (ngSubmit)="submit()">
            <label>
              Password
              <input type="password" formControlName="password" autocomplete="new-password" />
              <small class="muted">At least 8 characters; not a common password.</small>
            </label>
            <label>
              Repeat password
              <input type="password" formControlName="repeat" autocomplete="new-password" />
            </label>
            <button type="submit" class="btn btn-primary btn-block" [disabled]="busy()">
              {{ busy() ? 'Please wait…' : 'Save and sign in' }}
            </button>
          </form>
          } @else {
            <p class="muted">Checking your link…</p>
          }
        }
      </div>
    </div>
  `,
})
export class SetPasswordComponent implements OnInit {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly location = inject(Location);
  private readonly fb = inject(FormBuilder).nonNullable;

  readonly link = signal<LinkInfo | null>(null);
  readonly invalid = signal(false);
  readonly busy = signal(false);
  readonly error = signal('');
  private token = '';

  readonly form = this.fb.group({
    password: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(72)]],
    repeat: ['', Validators.required],
  });

  ngOnInit(): void {
    this.token = this.readToken();
    this.location.replaceState('/set-password');
    if (!this.token) {
      this.invalid.set(true);
      return;
    }
    this.auth.inspectLink(this.token).subscribe({
      next: (info) => this.link.set(info),
      error: () => this.invalid.set(true),
    });
  }

  submit(): void {
    const value = this.form.getRawValue();
    if (this.form.invalid) {
      this.error.set('The password needs at least 8 characters.');
      return;
    }
    if (value.password !== value.repeat) {
      this.error.set('The two passwords are not the same.');
      return;
    }
    this.busy.set(true);
    this.error.set('');
    this.auth.setPassword(this.token, value.password).subscribe({
      next: () => this.router.navigateByUrl(this.auth.homeUrl()),
      error: (error) => {
        this.busy.set(false);
        if (error?.status === 410) {
          this.invalid.set(true);
        } else {
          this.error.set(errorMessage(error));
        }
      },
    });
  }

  /** Read from the real address: Angular's router keeps no fragment on a full page load from e-mail. */
  protected readToken(): string {
    return decodeURIComponent(window.location.hash.replace(/^#/, ''));
  }
}
