/** SUPER_ADMIN runs the platform; ADMIN and STAFF work in one company. */
export type Role = 'SUPER_ADMIN' | 'ADMIN' | 'STAFF';
export type InvoiceStatus = 'DRAFT' | 'ISSUED' | 'PAID' | 'VOID';

export interface UserInfo {
  id: string;
  fullName: string;
  email: string;
  role: Role;
  /** null for a SUPER_ADMIN, who belongs to no company. */
  tenantId: string | null;
  companyName: string | null;
}

export interface CompanyUser {
  id: string;
  fullName: string;
  email: string;
  role: Role;
  active: boolean;
  /** Invited by e-mail and has not chosen a password yet. */
  invited: boolean;
  createdAt: string;
}

export interface AuditEvent {
  occurredAt: string;
  tenantId: string | null;
  companyName: string | null;
  actorName: string | null;
  action: string;
  target: string | null;
  ip: string | null;
}

export type CompanyStatus = 'ACTIVE' | 'SUSPENDED';

export interface Company {
  id: string;
  name: string;
  schemaName: string;
  status: CompanyStatus;
  statusChangedAt: string | null;
  createdAt: string;
  users: number;
  schemaVersion: string | null;
  pendingMigrations: number;
}

export interface OnboardedCompany {
  company: Company;
  /** Received an invitation e-mail to choose a password. */
  adminEmail: string;
}

/**
 * The access token is also in the body for API clients; the app ignores it. The browser keeps
 * the session in HttpOnly cookies, which no script, including an injected one, can read.
 */
export interface TokenResponse {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
  user: UserInfo;
}

export interface SessionResponse {
  expiresIn: number;
  user: UserInfo;
}

/** Who an invitation or password reset link is for. */
export interface LinkInfo {
  purpose: 'INVITATION' | 'PASSWORD_RESET';
  fullName: string;
  email: string;
  companyName: string | null;
}

export interface Page<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface Product {
  id: string;
  sku: string;
  name: string;
  unitPrice: number;
  stockQuantity: number;
  /** Sent back when editing, so an edit of an outdated copy is refused. */
  version: number;
  updatedAt: string;
}

export interface Customer {
  id: string;
  name: string;
  email: string | null;
  phone: string | null;
  address: string | null;
  version: number;
}

export interface CustomerRef {
  id: string;
  name: string;
}

export interface InvoiceSummary {
  id: string;
  number: string | null;
  status: InvoiceStatus;
  customer: CustomerRef;
  issueDate: string | null;
  dueDate: string;
  total: number;
  overdue: boolean;
}

export interface InvoiceLine {
  lineNo: number;
  productId: string;
  description: string;
  quantity: number;
  unitPrice: number;
  lineTotal: number;
}

export interface Invoice extends InvoiceSummary {
  taxRate: number;
  subtotal: number;
  taxAmount: number;
  notes: string | null;
  paidAt: string | null;
  createdAt: string;
  lines: InvoiceLine[];
}

export interface Dashboard {
  products: number;
  customers: number;
  invoices: Record<InvoiceStatus, { count: number; amount: number }>;
  overdueInvoices: number;
  paidThisMonth: number;
  lowStock: Product[];
}

/** RFC 9457 problem details, as returned by the backend for every error. */
export interface Problem {
  status: number;
  detail?: string;
  code?: string;
  errors?: Record<string, string>;
}
