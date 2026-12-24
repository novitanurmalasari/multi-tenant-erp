import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import {
  AuditEvent,
  Company,
  CompanyUser,
  Customer,
  Dashboard,
  Invoice,
  InvoiceStatus,
  InvoiceSummary,
  OnboardedCompany,
  Page,
  Product,
  Role,
} from './models';

export interface ProductInput {
  sku?: string;
  name: string;
  unitPrice: number;
  initialStock?: number;
  /** Required when updating: the version the form was loaded with. */
  version?: number;
}

export interface CustomerInput {
  name: string;
  email: string | null;
  phone: string | null;
  address: string | null;
  version?: number;
}

export interface InvoiceInput {
  customerId: string;
  dueDate: string;
  taxRate: number;
  notes: string | null;
  lines: { productId: string; quantity: number; unitPrice: number | null }[];
}

@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly http = inject(HttpClient);

  dashboard(): Observable<Dashboard> {
    return this.http.get<Dashboard>('/api/dashboard');
  }

  products(search = '', page = 0, size = 20): Observable<Page<Product>> {
    return this.http.get<Page<Product>>('/api/products', { params: paging(page, size).set('search', search) });
  }

  createProduct(input: ProductInput): Observable<Product> {
    return this.http.post<Product>('/api/products', input);
  }

  updateProduct(id: string, input: ProductInput): Observable<Product> {
    return this.http.put<Product>(`/api/products/${id}`, {
      name: input.name,
      unitPrice: input.unitPrice,
      version: input.version,
    });
  }

  adjustStock(id: string, change: number, reason: string): Observable<Product> {
    return this.http.post<Product>(`/api/products/${id}/stock-adjustments`, { change, reason });
  }

  customers(search = '', page = 0, size = 20): Observable<Page<Customer>> {
    return this.http.get<Page<Customer>>('/api/customers', { params: paging(page, size).set('search', search) });
  }

  createCustomer(input: CustomerInput): Observable<Customer> {
    return this.http.post<Customer>('/api/customers', input);
  }

  updateCustomer(id: string, input: CustomerInput): Observable<Customer> {
    return this.http.put<Customer>(`/api/customers/${id}`, input);
  }

  invoices(status: InvoiceStatus | '', search = '', page = 0, size = 20): Observable<Page<InvoiceSummary>> {
    let params = paging(page, size).set('search', search);
    if (status) {
      params = params.set('status', status);
    }
    return this.http.get<Page<InvoiceSummary>>('/api/invoices', { params });
  }

  invoice(id: string): Observable<Invoice> {
    return this.http.get<Invoice>(`/api/invoices/${id}`);
  }

  createInvoice(input: InvoiceInput): Observable<Invoice> {
    return this.http.post<Invoice>('/api/invoices', input);
  }

  invoiceAction(id: string, action: 'issue' | 'pay' | 'void'): Observable<Invoice> {
    return this.http.post<Invoice>(`/api/invoices/${id}/${action}`, null);
  }

  /** The invoice as a PDF. Fetched like any API call, so an expired session is renewed first. */
  invoicePdf(id: string): Observable<Blob> {
    return this.http.get(`/api/invoices/${id}/pdf`, { responseType: 'blob' });
  }

  deleteInvoice(id: string): Observable<void> {
    return this.http.delete<void>(`/api/invoices/${id}`);
  }

  // Company users (admins only)

  users(): Observable<CompanyUser[]> {
    return this.http.get<CompanyUser[]>('/api/users');
  }

  /** Adds the user and e-mails them an invitation link to choose their password. */
  inviteUser(input: { fullName: string; email: string; role: Role }): Observable<CompanyUser> {
    return this.http.post<CompanyUser>('/api/users', input);
  }

  updateUser(id: string, change: { role?: Role; active?: boolean }): Observable<CompanyUser> {
    return this.http.patch<CompanyUser>(`/api/users/${id}`, change);
  }

  resendInvitation(id: string): Observable<CompanyUser> {
    return this.http.post<CompanyUser>(`/api/users/${id}/invitation`, null);
  }

  /** E-mails the colleague a link to choose a new password; the admin never sees it. */
  sendPasswordReset(id: string): Observable<CompanyUser> {
    return this.http.post<CompanyUser>(`/api/users/${id}/password-reset`, null);
  }

  /** The company's trail for an admin; the whole platform's for the platform admin. */
  audit(platform: boolean, limit = 100): Observable<AuditEvent[]> {
    return this.http.get<AuditEvent[]>(platform ? '/api/platform/audit' : '/api/audit', {
      params: new HttpParams().set('limit', limit),
    });
  }

  // Platform administration (platform admins only)

  companies(): Observable<Company[]> {
    return this.http.get<Company[]>('/api/platform/companies');
  }

  onboardCompany(input: { companyName: string; adminName: string; adminEmail: string }): Observable<OnboardedCompany> {
    return this.http.post<OnboardedCompany>('/api/platform/companies', input);
  }

  setCompanyStatus(id: string, action: 'suspend' | 'activate'): Observable<Company> {
    return this.http.post<Company>(`/api/platform/companies/${id}/${action}`, null);
  }

  deleteCompany(id: string): Observable<void> {
    return this.http.delete<void>(`/api/platform/companies/${id}`);
  }
}

function paging(page: number, size: number): HttpParams {
  return new HttpParams().set('page', page).set('size', size);
}
