-- Business data of ONE company. Flyway runs these files once for every tenant schema
-- (tenant_<id>), so tables carry no tenant_id column: the schema is the boundary.

CREATE TABLE products (
    id              UUID          PRIMARY KEY,
    sku             VARCHAR(50)   NOT NULL,
    name            VARCHAR(150)  NOT NULL,
    unit_price      NUMERIC(19,2) NOT NULL CHECK (unit_price >= 0),
    stock_quantity  INTEGER       NOT NULL CHECK (stock_quantity >= 0),
    version         BIGINT        NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ   NOT NULL,
    updated_at      TIMESTAMPTZ   NOT NULL,
    CONSTRAINT uq_products_sku UNIQUE (sku)
);

CREATE TABLE customers (
    id          UUID         PRIMARY KEY,
    name        VARCHAR(150) NOT NULL,
    email       VARCHAR(254),
    phone       VARCHAR(30),
    address     VARCHAR(500),
    created_at  TIMESTAMPTZ  NOT NULL,
    updated_at  TIMESTAMPTZ  NOT NULL
);

CREATE TABLE invoices (
    id           UUID          PRIMARY KEY,
    number       VARCHAR(30),
    customer_id  UUID          NOT NULL REFERENCES customers (id),
    status       VARCHAR(20)   NOT NULL,
    issue_date   DATE,
    due_date     DATE          NOT NULL,
    tax_rate     NUMERIC(5,2)  NOT NULL CHECK (tax_rate >= 0 AND tax_rate <= 100),
    subtotal     NUMERIC(19,2) NOT NULL,
    tax_amount   NUMERIC(19,2) NOT NULL,
    total        NUMERIC(19,2) NOT NULL,
    notes        VARCHAR(500),
    paid_at      TIMESTAMPTZ,
    version      BIGINT        NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ   NOT NULL,
    updated_at   TIMESTAMPTZ   NOT NULL,
    -- Drafts have no number yet; NULLs do not collide in a unique constraint.
    CONSTRAINT uq_invoices_number UNIQUE (number)
);

CREATE TABLE invoice_lines (
    id          UUID          PRIMARY KEY,
    invoice_id  UUID          NOT NULL REFERENCES invoices (id) ON DELETE CASCADE,
    line_no     INTEGER       NOT NULL,
    product_id  UUID          NOT NULL REFERENCES products (id),
    description VARCHAR(150)  NOT NULL,
    quantity    INTEGER       NOT NULL CHECK (quantity > 0),
    unit_price  NUMERIC(19,2) NOT NULL CHECK (unit_price >= 0),
    line_total  NUMERIC(19,2) NOT NULL
);

-- Gap-free invoice numbers per year (INV-2026-0001, INV-2026-0002, ...).
CREATE TABLE invoice_counters (
    year         INTEGER PRIMARY KEY,
    last_number  INTEGER NOT NULL
);
