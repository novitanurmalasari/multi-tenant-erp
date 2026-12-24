-- Indexes for the queries the app runs, so lists and the dashboard stay fast when a
-- company has many records. (Unique constraints on products.sku and invoices.number
-- already come with their own indexes.)

-- Product and customer lists are sorted by name.
CREATE INDEX idx_products_name ON products (name);
CREATE INDEX idx_customers_name ON customers (name);

-- Invoice list: newest first, optionally filtered by status.
CREATE INDEX idx_invoices_created ON invoices (created_at DESC);
CREATE INDEX idx_invoices_status_created ON invoices (status, created_at DESC);

-- Dashboard: overdue invoices (ISSUED, due_date in the past) and paid this month.
CREATE INDEX idx_invoices_status_due ON invoices (status, due_date);
CREATE INDEX idx_invoices_status_paid ON invoices (status, paid_at);

-- Foreign keys: PostgreSQL does not index them automatically.
CREATE INDEX idx_invoices_customer ON invoices (customer_id);
CREATE INDEX idx_invoice_lines_invoice ON invoice_lines (invoice_id);
CREATE INDEX idx_invoice_lines_product ON invoice_lines (product_id);
