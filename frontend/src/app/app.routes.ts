import { inject } from '@angular/core';
import { Routes } from '@angular/router';

import { authGuard, guestGuard, roleGuard } from './core/auth.guard';
import { AuthService } from './core/auth.service';
import { ShellComponent } from './layout/shell.component';

/** Business pages: for company users; a platform admin has no company to show. */
const companyOnly = roleGuard('ADMIN', 'STAFF');

export const routes: Routes = [
  {
    path: 'login',
    canActivate: [guestGuard],
    loadComponent: () => import('./pages/login/login.component').then((m) => m.LoginComponent),
    title: 'Sign in · Mini ERP',
  },
  {
    path: 'forgot-password',
    canActivate: [guestGuard],
    loadComponent: () =>
      import('./pages/forgot-password/forgot-password.component').then((m) => m.ForgotPasswordComponent),
    title: 'Forgot password · Mini ERP',
  },
  {
    // Opened from an e-mail; works whether or not someone is signed in in this browser.
    path: 'set-password',
    loadComponent: () => import('./pages/set-password/set-password.component').then((m) => m.SetPasswordComponent),
    title: 'Choose a password · Mini ERP',
  },
  {
    path: 'change-password',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./pages/change-password/change-password.component').then((m) => m.ChangePasswordComponent),
    title: 'Choose a password · Mini ERP',
  },
  {
    path: '',
    component: ShellComponent,
    canActivate: [authGuard],
    children: [
      { path: '', pathMatch: 'full', redirectTo: () => inject(AuthService).homeUrl() },
      {
        path: 'dashboard',
        canActivate: [companyOnly],
        loadComponent: () => import('./pages/dashboard/dashboard.component').then((m) => m.DashboardComponent),
        title: 'Dashboard · Mini ERP',
      },
      {
        path: 'products',
        canActivate: [companyOnly],
        loadComponent: () => import('./pages/products/products.component').then((m) => m.ProductsComponent),
        title: 'Products · Mini ERP',
      },
      {
        path: 'customers',
        canActivate: [companyOnly],
        loadComponent: () => import('./pages/customers/customers.component').then((m) => m.CustomersComponent),
        title: 'Customers · Mini ERP',
      },
      {
        path: 'invoices',
        canActivate: [companyOnly],
        loadComponent: () => import('./pages/invoices/invoice-list.component').then((m) => m.InvoiceListComponent),
        title: 'Invoices · Mini ERP',
      },
      {
        path: 'invoices/new',
        canActivate: [companyOnly],
        loadComponent: () => import('./pages/invoices/invoice-form.component').then((m) => m.InvoiceFormComponent),
        title: 'New invoice · Mini ERP',
      },
      {
        path: 'invoices/:id',
        canActivate: [companyOnly],
        loadComponent: () => import('./pages/invoices/invoice-detail.component').then((m) => m.InvoiceDetailComponent),
        title: 'Invoice · Mini ERP',
      },
      {
        path: 'users',
        canActivate: [roleGuard('ADMIN')],
        loadComponent: () => import('./pages/users/users.component').then((m) => m.UsersComponent),
        title: 'Users · Mini ERP',
      },
      {
        path: 'activity',
        canActivate: [roleGuard('ADMIN', 'SUPER_ADMIN')],
        loadComponent: () => import('./pages/activity/activity.component').then((m) => m.ActivityComponent),
        title: 'Activity · Mini ERP',
      },
      {
        path: 'platform',
        canActivate: [roleGuard('SUPER_ADMIN')],
        loadComponent: () => import('./pages/platform/platform.component').then((m) => m.PlatformComponent),
        title: 'Companies · Mini ERP',
      },
    ],
  },
  { path: '**', redirectTo: '' },
];
