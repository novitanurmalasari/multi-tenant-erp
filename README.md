# Multi-Tenant Mini ERP

[![CI](https://github.com/novitanurmalasari/multi-tenant-erp/actions/workflows/ci.yml/badge.svg)](https://github.com/novitanurmalasari/multi-tenant-erp/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-orange)
![Spring Boot 3.5](https://img.shields.io/badge/Spring%20Boot-3.5-6db33f)
![Angular 19](https://img.shields.io/badge/Angular-19-dd0031)
![PostgreSQL 16](https://img.shields.io/badge/PostgreSQL-16-336791)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

A small ERP for businesses of any size: products and stock, customers, and invoices that take goods out
of stock when they are issued. Many companies (tenants) share one application and one database, and
each company keeps its data in its **own PostgreSQL schema**.

![Dashboard](docs/screenshots/dashboard.png)

## What it shows

- **A schema per company.** Signing up creates a schema `tenant_<id>` with all business tables. The
  company id travels in the signed JWT, and every database connection the request uses is pointed at
  that schema, so a query cannot reach another company's tables, and another company's records answer
  `404`, as if they did not exist. One company can be backed up, restored or deleted on its own.
- **Migrations for every tenant.** Flyway migrates the shared control schema, then each company schema
  with its own history table: at sign-up for the new company, and at startup for all of them, so a new
  migration file reaches every tenant.
- **Stock that never goes negative under load.** Issuing an invoice locks the products it uses
  (`SELECT ... FOR UPDATE`, in id order to rule out deadlocks) and takes the goods out of stock in the
  same transaction. If one line is short, nothing changes.
- **Gap-free invoice numbers.** `INV-2026-0001`, `INV-2026-0002`, ... per company and year, from an
  atomic counter that rolls back with a failed issue, so numbers are never skipped or reused.
- **A real invoice lifecycle.** `DRAFT` → `ISSUED` → `PAID`, or `ISSUED` → `VOID` with the goods put
  back in stock. Totals and 11 % VAT are calculated on the server with `BigDecimal`.
- **Platform administration.** A platform admin, created from environment variables, onboards
  companies (schema, first admin invited by e-mail), sees each schema's migration state, suspends
  and deletes companies. Its token carries no company, so it cannot read any company's data.
  Self sign-up can be switched off (`SIGNUP_ENABLED=false`) for sales-led onboarding.
- **Users and roles, invited by e-mail.** A company admin invites colleagues as `ADMIN` or `STAFF`; they
  get a one-time link (72 hours) to choose their own password, so no password is ever seen by anyone
  else. "Forgot password" sends a one-hour link. Staff handle customers and invoices; only admins change
  products, prices and stock, void invoices and manage users.
- **An audit trail.** Sign-ins (also failed and blocked ones), user and company changes, price and
  stock changes and voided invoices are recorded with who, when and from which address. Company
  admins see their company's trail, the platform admin sees all of it.
- **A browser session no script can steal.** The access token (15 minutes) and a rotating refresh
  token (7 days) live in `HttpOnly`, `SameSite=Strict` cookies, with CSRF protection for changes. A
  refresh token that is used twice (stolen and replayed) ends the whole sign-in. Each request also
  checks the account, so a deactivated user, a suspended company, a changed password or role ends the
  session at once.
- **Invoices as PDF.** A4, with the company, the lines, VAT and totals in Rupiah, and a `DRAFT` or
  `VOID` watermark where it applies.
- **Observable.** One JSON log line per event with the request id (also returned as `X-Request-Id`),
  user and company; Prometheus metrics for latency per endpoint, sign-ins and invoices; a ready-made
  Grafana dashboard.
- **Measured.** A k6 load test of a working day across several companies:
  [about 520 requests per second at p95 122 ms](#performance) on a laptop.
- **Module boundaries that are tested.** ArchUnit rules fail the build when a module reaches into
  another module's tables or a dependency points the wrong way.
- **Full stack.** A Spring Boot REST API and an Angular 19 single-page app (standalone components,
  signals, typed reactive forms, lazy-loaded routes, an HTTP interceptor and route guards), shipped with
  PostgreSQL, Redis and a mail catcher in one `docker compose up`, and tested end to end with Playwright.

## Tech stack

| Layer | Choice |
|---|---|
| Backend | Java 21, Spring Boot 3.5 (Web, Data JPA, Validation, Security, OAuth2 Resource Server, Mail, Data Redis, Actuator) |
| Auth | Self-issued JWT (HS256) in HttpOnly cookies, rotating refresh tokens, CSRF tokens, BCrypt password hashes |
| Database | PostgreSQL 16, Flyway migrations per schema, Hibernate schema-per-tenant multi-tenancy |
| Shared state | Redis 7: rate-limit counters shared by all backend instances (atomic Lua script) |
| Documents and mail | OpenPDF for invoices, SMTP for invitation and reset links (MailHog locally) |
| Observability | Micrometer + Prometheus, Grafana dashboard, structured JSON logs (Elastic Common Schema) |
| Frontend | Angular 19, TypeScript, SCSS, no UI library |
| API docs | OpenAPI 3 + Swagger UI |
| Tests | JUnit 5, MockMvc, Testcontainers (PostgreSQL, Redis), ArchUnit, Jasmine + Karma, Playwright, k6 |
| Delivery | Dockerfiles for both apps, nginx as reverse proxy, Docker Compose, GitHub Actions CI, Dependabot |

## Run it

Requirements: Docker.

```bash
docker compose up -d --build
```

| What | Where |
|---|---|
| The app | http://localhost:4200 (or `FRONTEND_PORT=4300 docker compose up -d --build` if 4200 is taken) |
| Company admin | **demo@example.com** / **demo12345** |
| Company staff | **staff@example.com** / **demo12345** |
| Platform admin | **platform@example.com** / **platform12345** |
| E-mails (invitations, reset links) | MailHog at http://localhost:8026 |
| Swagger UI | http://localhost:8080/swagger-ui.html |
| PostgreSQL | `localhost:5453`, database / user / password `erp` |
| Prometheus, Grafana | `docker compose --profile observability up -d`: http://localhost:9090, http://localhost:3001 (dashboard "Mini ERP") |

The `demo` profile (on in Docker Compose) creates a sample company with products, customers and
invoices, a staff user and a platform admin the first time it starts. These demo passwords and the
compose JWT secret are public, which is why the backend refuses that secret outside the demo profile.
You can also press **Create a company workspace** to register a second company and check that it sees
none of the demo data. `docker compose down -v` deletes the data.

Every host port can be moved with a variable if it is taken: `FRONTEND_PORT`, `BACKEND_PORT`,
`DB_PORT`, `MAILHOG_PORT`, `PROMETHEUS_PORT`, `GRAFANA_PORT`. Redis and MailHog's SMTP port are not
published at all; only the backend uses them.

### Without Docker for the apps

```bash
docker compose up -d db                           # only the database (rate limits in memory, mail to the log)
cd backend && JWT_SECRET=$(openssl rand -base64 48) ./mvnw spring-boot:run -Dspring-boot.run.profiles=demo   # terminal 1: API on :8080
cd frontend && npm install && npm start           # terminal 2: UI on :4200, /api proxied to :8080
```

## Why a modular monolith, not microservices

The backend is one Spring Boot application, organised in feature packages (`auth`, `platform`,
`user`, `tenant`, `product`, `customer`, `invoice`) that talk to each other through services, not
through each other's tables. That is a deliberate choice, not a starting point I ran out of time on:

- **Issuing an invoice is one transaction.** It locks the products, takes the stock, takes the next
  invoice number and changes the status, all or nothing. Split into an inventory and an invoicing
  service, the same step becomes a saga over a message broker: compensating actions when the second
  half fails, a reserved-but-not-yet-taken stock state, idempotent consumers, and a window in which
  the two services disagree. For an ERP whose numbers must add up, that is a lot of new failure modes
  for no gain at this size. (I built that pattern separately, in
  [event-driven-orders](https://github.com/novitanurmalasari/event-driven-orders), to show the cost.)
- **Tenancy is cross-cutting.** Schema-per-tenant routing, migrations and the account check apply to
  every module. In one process they are written once; across services each one would re-implement
  them, and one mistake would leak data.
- **It scales the way an ERP needs.** The application is stateless, so more instances go behind a load
  balancer; the database is the real limit, and the schema-per-tenant layout lets the largest companies
  move to a database of their own without code changes.
- **One team, one deployment.** Microservices pay off when separate teams need to release
  independently or parts of the system have very different load. Neither is true here yet.

The package boundaries are the seams: if one area, say reporting, ever needs to scale or be released
on its own, it can be cut out along them, and that is the moment to pay the distributed-systems cost.

## Architecture

```mermaid
flowchart LR
    Browser -->|HTTPS, session cookies| Nginx[nginx: Angular app]
    Nginx -->|/api + X-Request-Id| API[Spring Boot API]
    API -->|search_path = company schema| DB[(PostgreSQL)]
    API -->|rate-limit counters| Redis[(Redis)]
    API -->|invitations, reset links| SMTP[SMTP / MailHog]
    Prometheus -->|:8081/actuator/prometheus| API
    Grafana --> Prometheus
```

```
PostgreSQL database "erp"
├── public                     control plane: tenants (schema_name, status), users (role, active, session_version),
│                              refresh_tokens and account_tokens (hashes only), audit_log
├── tenant_9b0466a4...         Toko Maju Jaya: products, customers, invoices, invoice_lines, invoice_counters
└── tenant_70c90645...         another company: the same tables, its own data
```

```
backend/src/main/java/io/github/novitanurmalasari/erp
├── auth        Register, login, cookies, refresh tokens, invitation and reset links, password rules, rate limits, provisioning
├── audit       Audit trail: writer and read endpoints
├── platform    Platform admin: onboard, suspend, delete companies; bootstrap from env
├── user        Company admins manage their users and roles
├── tenant      Picks the company schema from the JWT, creates and migrates schemas
├── product     Products and stock adjustments
├── customer    Customers
├── invoice     Invoices, lines, lifecycle, invoice numbers, PDF
├── dashboard   Key figures for the signed-in company
├── mail        Sends e-mail after the transaction commits, in the background
├── observability Request id for logs and responses
├── demo        Sample data for the "demo" profile
├── common      Problem-detail errors, paging, rate limiters (memory and Redis), secure tokens
└── config      Security rules by role, CSRF, per-request account check, JWT secret guard, OpenAPI, clock

frontend/src/app
├── core        Auth service, interceptor (renews the session on 401), guards, API client, models
├── layout      Sidebar shell, navigation by role
├── pages       Login, forgot / set / change password, dashboard, products, customers, invoices, users, platform, activity
└── shared      Rupiah pipe, status badge, pager
```

### How a request finds its tenant

1. `POST /api/auth/login` checks the BCrypt hash and creates a JWT with the claims `tenant`, `roles`,
   `name` and `sv` (session version), signed with the server's secret. A platform admin's token has no
   `tenant` claim at all. The browser gets it as the `erp_access` cookie (`HttpOnly`, `SameSite=Strict`,
   `Path=/api`, 15 minutes), next to the `erp_refresh` cookie (7 days, only sent to `/api/auth`).
   API clients such as Swagger or k6 use the same token from the response body as a bearer header.
2. The browser sends the cookie by itself. For a change (`POST`, `PUT`, `PATCH`, `DELETE`) Angular
   also copies the `XSRF-TOKEN` cookie into an `X-XSRF-TOKEN` header, which another site cannot read or
   set, so a forged cross-site request is refused (`403 CSRF_REJECTED`). When the access token has
   expired, the interceptor renews it once through `POST /api/auth/refresh` and repeats the request;
   parallel requests share one renewal.
3. Spring Security verifies the signature, issuer and expiry, then `AccountStatusFilter` reads the
   account once: inactive user, suspended company or an outdated session version means `401`. It also
   puts the user and company into the logging context. The role rules decide the rest.
   `TenantIdentifierResolver` turns the
   `tenant` claim into the schema name `tenant_<id>` when the transaction opens its Hibernate session.
4. `SchemaPerTenantConnectionProvider` sets the pooled connection's schema (`search_path`) to that
   schema, so the unqualified table names in every query, the dashboard's aggregates included, resolve
   to that company's tables. The schema is reset before the connection goes back to the pool.
5. Tenants and users are mapped to the `public` schema explicitly; login needs them before any
   company is known.

The schema name is derived from the id in the signed token and checked against `tenant_[0-9a-f]{32}`,
never taken from user input. Without a signed-in user the connection stays on `public`, which has no
business tables, so a mistake fails instead of reaching some company's data.

### Schema per company: why, and the cost

| | Schema per company (this project) | Shared tables with a `tenant_id` column |
|---|---|---|
| Backup, restore or delete one company | `pg_dump -n tenant_...`, `DROP SCHEMA` | Filtered export and delete in every table |
| Isolation | Separate tables; a query cannot cross over | A filter on every query |
| Sign-up | Creates a schema and runs the migrations | One insert |
| Migrations | Run once per company (at startup here) | Run once |
| Many thousands of tiny tenants | Heavier: one set of tables each | Lighter |

The target is companies from small to large that care about having their data kept apart and handled
on its own, so this project takes the schema per company and pays for it with per-schema migrations.
For very large customers the same layout extends to a database of their own.

### Backing up one company

```bash
docker compose exec db psql -U erp -d erp -c "select name, schema_name from tenants"
docker compose exec db pg_dump -U erp -d erp -n tenant_<id> > company.sql   # only that company
```

### Issuing an invoice

```mermaid
sequenceDiagram
    participant UI as Angular
    participant API as InvoiceService
    participant DB as PostgreSQL
    UI->>API: POST /api/invoices/{id}/issue
    API->>DB: load invoice and lines (must be DRAFT)
    API->>DB: SELECT products ... ORDER BY id FOR UPDATE
    API->>API: subtract quantities, or fail with INSUFFICIENT_STOCK
    API->>DB: UPSERT invoice_counters (in the company's schema) ... RETURNING last_number
    API->>DB: invoice: ISSUED, number, issue date; COMMIT
    API-->>UI: 200 with the issued invoice
```

`GET /api/invoices/{id}/pdf` renders the invoice with OpenPDF: A4, the company and customer, the lines
in a table whose header repeats on every page, VAT and totals as `Rp 1.440.780,00`, and a diagonal
`DRAFT` or `VOID` watermark, so a draft cannot be passed off as a bill.

The products are deliberately *not* loaded together with the invoice: Hibernate would then hand back
those already-loaded copies from the locking query, with stock values read before the lock. The
concurrency test caught exactly this during development.

## API

All endpoints except `/api/auth/**` need a session: the `erp_access` cookie (plus the CSRF header for
changes) or a bearer token. Errors are RFC 9457 problem details with a
stable `code`, for example `INSUFFICIENT_STOCK`, `INVALID_INVOICE_STATUS`, `CONCURRENT_UPDATE`,
`TENANT_SUSPENDED`. The Role column says who may call it (Staff includes Admin).

| Method | Path | Role | Description |
|---|---|---|---|
| `GET` | `/api/auth/options` | anyone | Whether self sign-up is open |
| `POST` | `/api/auth/register` | anyone | Create a company and its first admin (`403` when sign-up is off, `429` after 5 per address per hour) |
| `POST` | `/api/auth/login` | anyone | Sign in: session cookies, and the token in the body for API clients (`429` after 5 wrong passwords per e-mail or 30 per address in 15 min) |
| `POST` | `/api/auth/refresh` | refresh cookie | New session cookies; the refresh token is rotated |
| `POST` | `/api/auth/logout` | anyone | Revokes the refresh token and clears the cookies |
| `POST` | `/api/auth/password-reset` | anyone | E-mail a reset link (always `202`, so it does not reveal accounts; 5 per hour per e-mail and per address) |
| `POST` | `/api/auth/link` | link holder | Who an invitation or reset link is for (`410 LINK_INVALID` when used or expired) |
| `POST` | `/api/auth/password` | link holder | Choose a password with the link and sign in |
| `GET` | `/api/account` | signed in | The signed-in user |
| `POST` | `/api/account/password` | signed in | Change the password; ends other sessions |
| `GET` `POST` | `/api/platform/companies` | Platform admin | List with migration state / onboard a company (its admin is invited by e-mail) |
| `POST` | `/api/platform/companies/{id}/suspend` `/activate` | Platform admin | Suspend / reactivate |
| `DELETE` | `/api/platform/companies/{id}` | Platform admin | Delete a suspended company and drop its schema |
| `GET` `POST` | `/api/users` | Admin | List / invite a user by e-mail |
| `PATCH` | `/api/users/{id}` | Admin | Change role or (de)activate; ends their sessions |
| `POST` | `/api/users/{id}/invitation` | Admin | Send the invitation again (the old link stops working) |
| `POST` | `/api/users/{id}/password-reset` | Admin | E-mail the colleague a reset link |
| `GET` | `/api/audit` | Admin | The company's audit trail |
| `GET` | `/api/platform/audit` | Platform admin | Every company's audit trail (`?tenantId=` for one) |
| `GET` | `/api/dashboard` | Staff | Totals by status, overdue count, paid this month, low stock |
| `GET` / `POST` | `/api/products` | Staff / Admin | List (search, paging) / create |
| `GET` / `PUT` | `/api/products/{id}` | Staff / Admin | Read / change name and price (send `version`) |
| `POST` | `/api/products/{id}/stock-adjustments` | Admin | Receive goods or write them off |
| `GET` `POST` | `/api/customers` | Staff | List / create |
| `GET` `PUT` | `/api/customers/{id}` | Staff | Read / update (send `version`) |
| `GET` `POST` | `/api/invoices` | Staff | List (status filter, search) / create a draft |
| `GET` `DELETE` | `/api/invoices/{id}` | Staff | Read / delete a draft |
| `GET` | `/api/invoices/{id}/pdf` | Staff | The invoice as a PDF |
| `POST` | `/api/invoices/{id}/issue` | Staff | Take stock, assign the number |
| `POST` | `/api/invoices/{id}/pay` | Staff | Mark as paid |
| `POST` | `/api/invoices/{id}/void` | Admin | Cancel and put the stock back |
| `GET` | `:8081/actuator/prometheus` | network only | Metrics, on a management port that is not published |

## Concurrency control

| Situation | Protection |
|---|---|
| Many invoices take the same product at once | Products locked with `SELECT ... FOR UPDATE` in id order; `CHECK (stock_quantity >= 0)` as the last line |
| Two invoices issued at once | Atomic `INSERT ... ON CONFLICT DO UPDATE ... RETURNING` counter: unique, gap-free numbers |
| The same invoice issued, paid or voided twice at once (double click) | The invoice row is locked first; the second request sees the new status and gets `422` |
| Two people edit the same product or customer | The client sends the `version` it loaded; an outdated one gets `409 CONCURRENT_UPDATE` (plus `@Version` for simultaneous transactions) |
| Two admins demote each other at once | The company row is locked first, so the company always keeps an active admin |
| Two sign-ups with the same e-mail at once | Unique index on `lower(email)`; the loser's new schema is dropped again |
| Two products with the same SKU created at once | Flushed inside the transaction, so the unique constraint answers `409 SKU_TAKEN` |
| Many write-offs of the same product at once | The same product row lock as issuing; stock never below zero |
| Many sign-in guesses at once | The limit counts an attempt atomically before checking the password (in Redis, one Lua script per attempt), so parallel guesses cannot slip through, on any number of instances |
| Two tabs renew the session at the same moment | The refresh token is swapped with one atomic `UPDATE ... RETURNING`: one wins, the other gets `REFRESH_SUPERSEDED` and simply retries with the new cookie |
| An invitation link opened twice at once | The link is consumed with one atomic `UPDATE`; only the first sets the password |
| Anything else a parallel request changed first | A database constraint or lock failure is answered with `409`, never a `500` |

## Security

What is in place:

- **Session in cookies, not in JavaScript.** The access and refresh tokens are `HttpOnly`,
  `SameSite=Strict` cookies, `Secure` by default (`COOKIE_SECURE=false` only for the local HTTP
  stack), scoped to `/api` and `/api/auth`. An XSS bug could not read them; `localStorage` holds only
  the user's name and role for the menu.
- **CSRF protection** for cookie sessions: double-submit token (`XSRF-TOKEN` cookie, `X-XSRF-TOKEN`
  header). Requests with a bearer token need none: a browser never adds that header by itself. A test
  caught that Spring's resource server skips the CSRF check whenever it finds a token, cookie included;
  the cookie is therefore turned into a bearer header only after the CSRF check.
- **Refresh tokens** are random 256-bit values stored only as SHA-256 hashes, rotated on every use and
  grouped in families. Using an already-used token more than 30 seconds later means it was copied:
  the whole family is revoked and `SESSION_TOKEN_REUSED` is audited. Sign-out, password changes,
  deactivation and suspension revoke them too.
- **Invitation and reset links** are single-use, hashed in the database, expire (72 h / 1 h), and are
  invalidated when a newer one is sent. The token is in the URL fragment (`/set-password#...`), which
  browsers never send to a server or in a `Referer`, and the page removes it from the address bar.
  E-mails go out only after the transaction commits, in the background, so a slow mail server cannot
  slow down or undo the request. "Forgot password" answers `202` whether or not the account exists.
- BCrypt password hashes; the same answer and timing for a wrong password and an unknown or invited
  e-mail; at most 5 wrong passwords per e-mail and 30 per address in 15 minutes, 5 sign-ups per address
  per hour (each sign-up creates a schema), 5 reset links per hour. The counters live in Redis
  (`RATE_LIMIT_STORE=redis`), so they hold across instances; in memory for a single instance. The
  client address comes from nginx, which overwrites `X-Forwarded-For`, so it cannot be faked.
- Password rules: at least 8 characters, at most 72 bytes (BCrypt's limit, counted in bytes so long
  emoji passwords are refused instead of crashing), not a common password, not the e-mail name.
- HS256 JWTs with issuer check. The secret has no default: the app does not start without
  `JWT_SECRET`, and refuses the public compose secret outside the demo profile.
- Every request re-checks the account (one primary-key lookup), so deactivation, suspension, password
  and role changes take effect at once instead of when the token expires.
- Role rules in one place (`SecurityConfig`), tenant isolation by schema, schema names validated
  against a strict pattern before they reach SQL, parameterised queries only, request DTOs as records
  (no mass assignment). Unexpected errors answer `500 INTERNAL_ERROR` with only a reference id; the
  details go to the log under that id.
- nginx sends a strict Content Security Policy (scripts from the own origin only),
  `X-Frame-Options: DENY`, `nosniff`, `Referrer-Policy` and `Permissions-Policy`.
- An append-only audit trail of sign-ins, activations, reset requests, token reuse, and administrative
  and sensitive business actions.
- Input bounds everywhere a number could overflow (stock, quantities), and integer-safe stock arithmetic.
- Dependabot opens weekly pull requests for outdated Maven, npm, Docker, Compose and Actions dependencies.
- Swagger UI and the OpenAPI document are off unless `API_DOCS_ENABLED=true` (the demo turns them on).
  Actuator runs on a separate management port (8081 in the image) that is not published; Prometheus
  reaches it inside the network. The backend container runs as a non-root user.

Known trade-offs, and what production would add:

- `POST /api/auth/register` answers `409 EMAIL_TAKEN`, which tells whether an e-mail is registered.
  The sign-up limit slows down such probing; with e-mail verification at sign-up it would answer the
  same in both cases.
- A refresh token reused within 30 seconds is treated as two tabs refreshing at once, not as theft.
  That grace period is the price of not signing users out at random; it is short and audited.
- The backend's port 8080 is published for Swagger in the demo; in production only nginx is reachable.
- HTTPS and `Strict-Transport-Security` are expected at the load balancer or ingress.

## Observability

- **Request id.** nginx gives every API request an id (`X-Request-Id`), the backend returns it and
  puts it in the logging context with the user and company. Background work (sending e-mail) carries
  the context along. A user's screenshot of an error (`Reference: 6fbc2f04...`) leads straight to the
  log lines.
- **Structured logs.** In Docker every log line is one JSON object (Elastic Common Schema), ready for
  Loki, Elasticsearch or CloudWatch:

  ```json
  {"@timestamp":"2026-12-22T08:13:26.715Z","log":{"level":"INFO","logger":"...mail.Mailer"},
   "message":"Sent \"You are invited to Toko Maju Jaya on Mini ERP\" to dewi@...",
   "requestId":"460531b163f0579c28c5ca9c4d883aae","tenantId":"94df04b6-...","userId":"bb8e73b4-..."}
  ```

- **Metrics** at `/actuator/prometheus`: latency histograms per endpoint (`http_server_requests`),
  `erp_logins_total{outcome=success|failure|blocked}`, `erp_invoices_total{event=issued|paid|voided}`
  (counted only after the commit), the `erp_invoice_issue` timer (stock locks and numbering), JVM and
  connection-pool figures.
- **Grafana.** `docker compose --profile observability up -d` starts Prometheus and Grafana with the
  data source and the "Mini ERP" dashboard already provisioned.

![Grafana dashboard during the load test](docs/screenshots/grafana.png)

## Performance

`load/k6-invoices.js` simulates a working day: 5 companies, each with 5 customers and 20 products; 40
virtual users; 40 % invoice lists, 20 % dashboards, 20 % product searches, 10 % customer lists and 10 %
creating and issuing a three-line invoice (product row locks and invoice numbering under contention).
Requests go through nginx, as from a browser.

```bash
SIGNUPS_PER_IP=1000 docker compose up -d --build --wait       # setup registers the companies
docker run --rm -i --network multi-tenant-erp_default -e BASE_URL=http://frontend \
  grafana/k6 run - < load/k6-invoices.js
```

Result on a laptop (Windows 11, Docker Desktop; backend, PostgreSQL, Redis and nginx in containers),
90 seconds:

| | p50 | p95 | p99 |
|---|---|---|---|
| Reads (lists, dashboard) | 48 ms | 122 ms | 174 ms |
| Writes (create, issue) | 70 ms | 156 ms | 224 ms |
| Create and issue an invoice (two requests) | 147 ms | 285 ms | 395 ms |

About 49,900 requests at **517 requests per second**, **0 errors**, about 4,500 invoices issued.
The thresholds in the script (p95 reads < 300 ms, writes < 800 ms, errors < 1 %) make the run fail
when performance regresses. Inside the backend, issuing takes 25 to 50 ms at p95 (`erp_invoice_issue`).

## Tests

```bash
cd backend && ./mvnw verify                                   # needs Docker (Testcontainers)
cd frontend && npx ng test --watch=false --browsers=ChromeHeadless
docker compose up -d --build --wait && cd frontend && npx playwright test   # end to end
```

The end-to-end tests expect the app at http://localhost:4300 and MailHog at http://localhost:8026
(`E2E_BASE_URL`, `E2E_MAILHOG_URL` to change them); `E2E_CHANNEL=chrome` uses an installed Chrome
instead of `npx playwright install chromium`.

161 backend tests (unit tests of the domain rules plus integration tests against a real PostgreSQL and
Redis) cover 97 % of the backend's lines and 83 % of its branches (JaCoCo report in
`backend/target/site/jacoco/index.html`); 75 frontend tests cover 83 % of the frontend's lines
(`--code-coverage` for the report); 4 Playwright tests drive the whole stack in Chromium, in CI too.

Backend unit tests, without Spring or a database: invoice totals, VAT rounding and the status rules,
stock arithmetic and its bounds, the password rules, session versions, the sliding-window limiter
(including 200 parallel attempts), the sign-in, sign-up and reset limits, version checks, schema-name
validation against injection, the JWT secret guard, the PDF layout (money format, watermark, page
breaks), the mail sender (after commit only, failures contained, log context carried along), and the
error handler (no internals, a reference id).

**Module boundaries** (ArchUnit, `ModuleBoundaryTests`): every package is a known module; modules have
no cycles and depend only on the modules listed for them (for example `invoice` on `customer` and
`product`, never the other way round); a module's repositories, that is its tables, are used only by
that module and a few listed readers; nothing depends on a controller; only `tenant` runs Flyway; only
`tenant`, `auth` and `platform` create or drop schemas.

Backend (against a real PostgreSQL 16, and Redis 7 for the shared limiter):

- **Tenant isolation**: lists, look-ups, updates, stock changes and invoicing across two companies;
  SKUs and invoice numbers are counted per company.
- **Tenant schemas**: sign-up creates the company's schema and its data lands there, `public` holds no
  business tables, every schema has all migrations and the query indexes, the startup migration
  reaches every company and can run again, and a rejected sign-up leaves no schema behind.
- **Invoices**: totals and VAT rounding, sequential numbers, all-or-nothing issuing when stock is
  short, voiding, the allowed status changes, dashboard figures, filtering, the PDF download (file
  name, content type, another company's invoice is `404`).
- **Session cookies**: `HttpOnly`/`Secure`/`SameSite` flags and paths; a change with only the cookie is
  refused (`CSRF_REJECTED`) and works with the header; the CSRF token stays the same across requests;
  refresh rotates the token and keeps it out of the body; a reused refresh token ends the whole sign-in;
  sign-out revokes; a password change ends other browsers; a suspended company cannot refresh.
- **Invitations and reset links**: an invited user cannot sign in until they choose a password; the
  link works once, expires, and an older link dies when a new one is sent; weak passwords are refused
  without using up the link; "forgot password" answers the same for unknown e-mails and re-sends the
  invitation to an invited user; the e-mail goes out only after the commit.
- **Auth**: register and login, the same answer for a wrong password and an unknown e-mail, duplicate
  e-mails, missing and forged tokens, validation; sign-up switched off; the JWT secret guard.
- **Platform admin**: onboarding invites the company's admin, no access to business data, company
  admins locked out of the platform API, suspension ending live sessions and blocking sign-in,
  deleting only after suspension (and the schema is gone), the sign-in limit.
- **Users and roles**: an invited user joins only the inviting company; staff can invoice but cannot
  void, change products, prices or stock, or manage users; admins cannot touch another company's
  users; deactivation ends the session at once; two admins demoting each other leave one admin;
  reset links and re-sent invitations.
- **Concurrency**: 30 invoices compete for 40 items on 16 threads, half of them listing the products in
  the opposite order. Exactly 20 are issued, stock ends at 0, and they get numbers 1 to 20 without gaps.
  The same invoice issued 8 times at once is issued once. Edits from an outdated version are refused.
  Ten parallel creates of one SKU give one product and nine clean `409`s. Thirty parallel write-offs
  against a stock of 20 leave exactly 0.
- **Abuse limits**: 40 parallel password guesses at one account give exactly 5 tries; one address
  trying 30 accounts is stopped; sign-ups and reset links per address are limited; the Redis limiter
  slides, releases, is atomic under parallel attempts and works with the application's microsecond clock.
- **Observability**: the request id is generated, taken over from nginx, and refused when it could
  forge log lines; sign-ins and invoice events are counted, refused issues timed but not counted.
- **Audit**: admin and business actions are recorded with the actor and detail; a company sees only its
  own trail; failed and successful sign-ins reach the platform trail; the trail of a deleted company
  stays; staff cannot read it.
- **Password rules**: weak passwords and passwords over 72 bytes are refused cleanly.
- **Demo data**: the sample company, admin and staff user of the `demo` profile.

Frontend: the auth service and interceptor (no token stored anywhere scripts can read, no bearer
header, renewing an expired session and repeating the request, one shared renewal for parallel
requests, "refreshed by another tab" counted as success, sign-out when renewal fails, sign-out on the
server, start page by role), the route guards, the navigation per role, the sign-in page (sign-up link
only when open, "forgot password" link, backend messages), the set-password page (welcome for an
invitation, token removed from the address bar, expired links), "forgot password", the password
change, the users page (invitation instead of a password, invited status, resend and reset links,
confirmation before deactivating), the platform page (delete only after suspension and only with the
exact name), the activity page, staff seeing products read-only and no Void button, the PDF download,
and the version sent with an edit. The dashboard (overdue and sold-out marking), customers (validation,
empty fields sent as null, version and conflict message), the invoice list (status filter from a link,
overdue dates) and the invoice form (price taken from the product, totals with tax, at least one line,
saving and opening the draft, error recovery).

End to end (Playwright, `frontend/e2e`), against nginx, the backend, PostgreSQL, Redis and MailHog:

- an admin creates a product, invoices three of them, issues the invoice, downloads the PDF
  (`INV-....pdf`, a real PDF) and sees the stock drop from 10 to 7;
- an admin invites a colleague, the test reads the e-mail from MailHog's API, the colleague opens the
  link in their own browser, chooses a password, lands on the dashboard without the admin-only pages,
  and the link no longer works a second time;
- the session cookies are `HttpOnly` and invisible to `document.cookie`, `localStorage` holds no
  token, and after the access cookie is removed the app renews the session without the user noticing;
- the platform admin onboards a company (the admin's invitation arrives) and suspends it.

The screenshots in this README are taken by Playwright too (`npm run screenshots`), so they always
show the current UI.

## Screenshots

| Invoices | Invoice (with PDF download) |
|---|---|
| ![Invoices](docs/screenshots/invoices.png) | ![Invoice](docs/screenshots/invoice-detail.png) |
| **New invoice** | **Users: invitations by e-mail** |
| ![New invoice](docs/screenshots/invoice-new.png) | ![Users](docs/screenshots/users.png) |
| **The invited colleague chooses a password** | **Platform admin: companies and their schemas** |
| ![Set password](docs/screenshots/set-password.png) | ![Platform](docs/screenshots/platform.png) |
| **Audit trail** | **Mobile** |
| ![Activity](docs/screenshots/activity.png) | ![Mobile](docs/screenshots/mobile.png) |

## Possible next steps

- E-mail verification at sign-up (then `register` can answer the same for taken e-mails)
- A database of their own for the largest customers, chosen per company (the schema layout stays the same)
- Running tenant migrations in a separate job when there are many companies, instead of at startup
- Purchase orders and a stock movement history
- Sending the invoice PDF to the customer by e-mail
- Tracing across nginx and the backend with OpenTelemetry, next to the request id
- An external identity provider (Keycloak) for companies that want single sign-on

## License

[MIT](LICENSE)
