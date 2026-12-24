-- Optimistic locking for customers, as products and invoices already have: an edit
-- based on an outdated copy is refused instead of silently overwriting a newer one.
ALTER TABLE customers ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
