import { Role, UserInfo } from '../core/models';

/** Stores a signed-in user as AuthService keeps it, before the service is created. */
export function signInAs(role: Role, changes: Partial<UserInfo> = {}): UserInfo {
  const user: UserInfo = {
    id: 'u-' + role.toLowerCase(),
    fullName: 'Test ' + role,
    email: role.toLowerCase() + '@example.com',
    role,
    tenantId: role === 'SUPER_ADMIN' ? null : 't1',
    companyName: role === 'SUPER_ADMIN' ? null : 'Acme',
    ...changes,
  };
  localStorage.setItem('erp.user', JSON.stringify(user));
  return user;
}
