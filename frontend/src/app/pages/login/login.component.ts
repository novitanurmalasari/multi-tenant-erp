import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';

import { AuthService } from '../../core/auth.service';
import { errorMessage } from '../../core/errors';

@Component({
  selector: 'app-login',
  imports: [ReactiveFormsModule, RouterLink],
  template: `
    <div class="auth-page">
      <div class="auth-card card">
        <h1>Mini ERP</h1>
        <p class="muted">
          {{ mode() === 'login' ? 'Sign in to your company workspace.' : 'Create a workspace for your company.' }}
        </p>

        @if (error()) {
          <div class="alert alert-error" role="alert">{{ error() }}</div>
        }

        <form [formGroup]="form" (ngSubmit)="submit()">
          @if (mode() === 'register') {
            <label>Company name <input formControlName="companyName" autocomplete="organization" /></label>
            <label>Your name <input formControlName="fullName" autocomplete="name" /></label>
          }
          <label>E-mail <input type="email" formControlName="email" autocomplete="email" /></label>
          <label>
            Password
            <input type="password" formControlName="password"
                   [attr.autocomplete]="mode() === 'login' ? 'current-password' : 'new-password'" />
            @if (mode() === 'register') {
              <small class="muted">At least 8 characters.</small>
            } @else {
              <a class="small forgot" routerLink="/forgot-password">Forgot password?</a>
            }
          </label>
          <button type="submit" class="btn btn-primary btn-block" [disabled]="busy()">
            {{ busy() ? 'Please wait…' : mode() === 'login' ? 'Sign in' : 'Create workspace' }}
          </button>
        </form>

        @if (signupEnabled()) {
          <p class="auth-switch">
            @if (mode() === 'login') {
              New here? <button type="button" class="link" (click)="switchMode('register')">Create a company workspace</button>
            } @else {
              Already registered? <button type="button" class="link" (click)="switchMode('login')">Sign in</button>
            }
          </p>
        }
      </div>
    </div>
  `,
})
export class LoginComponent implements OnInit {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly fb = inject(FormBuilder).nonNullable;

  readonly mode = signal<'login' | 'register'>('login');
  readonly busy = signal(false);
  readonly error = signal('');
  /** Hidden until the backend says self sign-up is open. */
  readonly signupEnabled = signal(false);

  readonly form = this.fb.group({
    companyName: [''],
    fullName: [''],
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required]],
  });

  ngOnInit(): void {
    this.auth.options().subscribe({ next: (options) => this.signupEnabled.set(options.signupEnabled), error: () => {} });
  }

  switchMode(mode: 'login' | 'register'): void {
    this.mode.set(mode);
    this.error.set('');
    const required = mode === 'register' ? [Validators.required] : [];
    this.form.controls.companyName.setValidators(required);
    this.form.controls.fullName.setValidators(required);
    this.form.controls.password.setValidators(
      mode === 'register' ? [Validators.required, Validators.minLength(8)] : [Validators.required],
    );
    Object.values(this.form.controls).forEach((control) => control.updateValueAndValidity());
  }

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.error.set(
        this.mode() === 'register'
          ? 'Fill in every field; the password needs at least 8 characters.'
          : 'Enter your e-mail and password.',
      );
      return;
    }
    const value = this.form.getRawValue();
    const request =
      this.mode() === 'login' ? this.auth.login(value.email, value.password) : this.auth.register(value);
    this.busy.set(true);
    this.error.set('');
    request.subscribe({
      next: () => this.router.navigateByUrl(this.auth.homeUrl()),
      error: (error) => {
        this.error.set(errorMessage(error));
        this.busy.set(false);
      },
    });
  }
}
