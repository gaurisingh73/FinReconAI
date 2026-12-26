CREATE TABLE IF NOT EXISTS reconciliation_mutex (id INTEGER PRIMARY KEY);
CREATE TABLE IF NOT EXISTS purchase_orders (
  po_number VARCHAR(100) PRIMARY KEY, vendor_code VARCHAR(80) NOT NULL,
  vendor_name VARCHAR(120) NOT NULL, subtotal NUMERIC(14,2) NOT NULL, gst_rate NUMERIC(5,2) NOT NULL
);
CREATE TABLE IF NOT EXISTS payments (
  payment_id VARCHAR(100) PRIMARY KEY, vendor_code VARCHAR(80) NOT NULL, invoice_number VARCHAR(100) NOT NULL,
  amount NUMERIC(14,2) NOT NULL, status VARCHAR(20) NOT NULL
);
CREATE TABLE IF NOT EXISTS invoices (
  id VARCHAR(36) PRIMARY KEY, vendor_code VARCHAR(80) NOT NULL, invoice_number VARCHAR(100) NOT NULL,
  po_number VARCHAR(100) NOT NULL, status VARCHAR(30) NOT NULL, source_name VARCHAR(255) NOT NULL,
  extraction_mode VARCHAR(20) NOT NULL, invoice_json TEXT NOT NULL, report_json TEXT NOT NULL,
  created_at VARCHAR(40) NOT NULL, updated_at VARCHAR(40) NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_invoice_identity ON invoices(vendor_code, invoice_number);
CREATE TABLE IF NOT EXISTS audit_events (
  id VARCHAR(36) PRIMARY KEY, invoice_id VARCHAR(36) NOT NULL REFERENCES invoices(id),
  action VARCHAR(30) NOT NULL, note TEXT NOT NULL, occurred_at VARCHAR(40) NOT NULL
);
