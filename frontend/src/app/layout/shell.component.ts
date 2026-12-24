import { Component, computed, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';

import { AuthService } from '../core/auth.service';
import { IconComponent, IconName, initials } from '../shared/icon.component';

interface NavItem { path: string; label: string; icon: IconName }
interface NavGroup { label: string; items: NavItem[] }

const DAILY_WORK: NavGroup[] = [
  { label: 'Overview', items: [{ path: '/dashboard', label: 'Dashboard', icon: 'home' }] },
  { label: 'Sales', items: [{ path: '/invoices', label: 'Invoices', icon: 'invoice' }] },
  {
    label: 'Records',
    items: [
      { path: '/products', label: 'Products', icon: 'box' },
      { path: '/customers', label: 'Customers', icon: 'people' },
    ],
  },
];

@Component({
  selector: 'app-shell',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, IconComponent],
  template: `
    <div class="shell">
      <aside class="sidebar">
        <div class="workspace">
          <span class="workspace-mark">{{ initialsOf(title()) }}</span>
          <div class="workspace-text">
            <strong [title]="title()">{{ title() }}</strong>
            <small>Mini ERP</small>
          </div>
        </div>

        <nav aria-label="Main">
          @for (group of nav(); track group.label) {
            <p class="nav-group">{{ group.label }}</p>
            @for (item of group.items; track item.path) {
              <a [routerLink]="item.path" routerLinkActive="active"><app-icon [name]="item.icon" /><span>{{ item.label }}</span></a>
            }
          }
        </nav>

        <div class="me">
          <div class="me-who">
            <span class="avatar">{{ initialsOf(auth.user()?.fullName) }}</span>
            <div class="me-text">
              <strong>{{ auth.user()?.fullName }}</strong>
              <small [title]="auth.user()?.email ?? ''">{{ roleLabel() }} · {{ auth.user()?.email }}</small>
            </div>
          </div>
          <div class="me-actions">
            <a routerLink="/change-password" class="me-action" aria-label="Change password" title="Change password"><app-icon name="key" /><span>Change password</span></a>
            <button type="button" class="me-action" aria-label="Sign out" title="Sign out" (click)="auth.logout()"><app-icon name="logout" /><span>Sign out</span></button>
          </div>
        </div>
      </aside>
      <main class="content">
        <router-outlet />
      </main>
    </div>
  `,
})
export class ShellComponent {
  readonly auth = inject(AuthService);
  readonly initialsOf = initials;

  readonly title = computed(() => (this.auth.isPlatformAdmin() ? 'Platform' : (this.auth.user()?.companyName ?? '')));

  readonly nav = computed<NavGroup[]>(() => {
    if (this.auth.isPlatformAdmin()) {
      return [
        { label: 'Platform', items: [{ path: '/platform', label: 'Companies', icon: 'building' }] },
        { label: 'Security', items: [{ path: '/activity', label: 'Activity', icon: 'pulse' }] },
      ];
    }
    return this.auth.isAdmin()
      ? [
          ...DAILY_WORK,
          {
            label: 'Team',
            items: [
              { path: '/users', label: 'Users', icon: 'team' },
              { path: '/activity', label: 'Activity', icon: 'pulse' },
            ],
          },
        ]
      : DAILY_WORK;
  });

  readonly roleLabel = computed(() => {
    switch (this.auth.user()?.role) {
      case 'SUPER_ADMIN':
        return 'Platform admin';
      case 'ADMIN':
        return 'Admin';
      default:
        return 'Staff';
    }
  });
}
