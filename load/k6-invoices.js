// Load test: several companies (each in its own schema) used at the same time, with the
// mix of a working day: mostly reading lists and the dashboard, and some invoices being
// created and issued (stock decrease and invoice numbering under row locks).
//
//   docker compose up -d --build --wait      (with SIGNUPS_PER_IP=1000, see README)
//   docker run --rm -i --network multi-tenant-erp_default -e BASE_URL=http://frontend \
//     grafana/k6 run - < load/k6-invoices.js
//
// API clients sign in with the bearer token from the login answer (no cookies, so no CSRF).
import http from 'k6/http';
import { check, fail } from 'k6';
import { Trend } from 'k6/metrics';

const BASE = __ENV.BASE_URL || 'http://localhost:4200';
const COMPANIES = Number(__ENV.COMPANIES || 5);
const PRODUCTS = 20;

const issueLatency = new Trend('invoice_create_and_issue', true);

export const options = {
  scenarios: {
    office_day: {
      executor: 'ramping-vus',
      startVUs: 0,
      stages: [
        { duration: '20s', target: Number(__ENV.VUS || 40) },
        { duration: __ENV.HOLD || '60s', target: Number(__ENV.VUS || 40) },
        { duration: '10s', target: 0 },
      ],
      gracefulRampDown: '10s',
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    'http_req_duration{kind:read}': ['p(95)<300'],
    'http_req_duration{kind:write}': ['p(95)<800'],
    invoice_create_and_issue: ['p(95)<1000'],
  },
  summaryTrendStats: ['avg', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

function json(body) {
  return { headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) };
}

function authed(token, kind) {
  return { headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' }, tags: { kind } };
}

export function setup() {
  const run = Date.now().toString(36);
  const companies = [];
  for (let c = 0; c < COMPANIES; c++) {
    const request = json({
      companyName: `Load ${run} ${c}`,
      fullName: `Load Admin ${c}`,
      email: `load-${run}-${c}@load.example`,
      password: 'load-test-pass-1',
    });
    const registered = http.post(`${BASE}/api/auth/register`, request.body, { headers: request.headers });
    if (registered.status !== 201) {
      fail(`register: ${registered.status} ${registered.body}`);
    }
    const token = registered.json('accessToken');
    const params = authed(token, 'setup');
    const customers = [];
    for (let i = 0; i < 5; i++) {
      customers.push(http.post(`${BASE}/api/customers`, JSON.stringify({ name: `Customer ${i}` }), params).json('id'));
    }
    const products = [];
    for (let i = 0; i < PRODUCTS; i++) {
      const product = http.post(`${BASE}/api/products`,
        JSON.stringify({ sku: `LD-${i}`, name: `Load product ${i}`, unitPrice: 10000 + i * 500, initialStock: 1000000 }), params);
      products.push(product.json('id'));
    }
    companies.push({ token, customers, products });
  }
  return { companies };
}

function pick(list) {
  return list[Math.floor(Math.random() * list.length)];
}

export default function ({ companies }) {
  const company = companies[(__VU - 1) % companies.length];
  const read = authed(company.token, 'read');
  const roll = Math.random();

  if (roll < 0.4) {
    check(http.get(`${BASE}/api/invoices?page=0&size=20`, read), { 'invoices 200': (r) => r.status === 200 });
  } else if (roll < 0.6) {
    check(http.get(`${BASE}/api/dashboard`, read), { 'dashboard 200': (r) => r.status === 200 });
  } else if (roll < 0.8) {
    check(http.get(`${BASE}/api/products?page=0&size=20&search=Load`, read), { 'products 200': (r) => r.status === 200 });
  } else if (roll < 0.9) {
    check(http.get(`${BASE}/api/customers?page=0&size=20`, read), { 'customers 200': (r) => r.status === 200 });
  } else {
    const write = authed(company.token, 'write');
    const started = Date.now();
    const lines = [];
    for (let i = 0; i < 3; i++) {
      lines.push({ productId: pick(company.products), quantity: 1 + Math.floor(Math.random() * 5) });
    }
    const created = http.post(`${BASE}/api/invoices`, JSON.stringify({
      customerId: pick(company.customers),
      dueDate: new Date(Date.now() + 30 * 86400000).toISOString().slice(0, 10),
      taxRate: 11,
      lines,
    }), write);
    if (check(created, { 'invoice created': (r) => r.status === 201 })) {
      const issued = http.post(`${BASE}/api/invoices/${created.json('id')}/issue`, null, write);
      check(issued, { 'invoice issued': (r) => r.status === 200 });
      issueLatency.add(Date.now() - started);
    }
  }
}
