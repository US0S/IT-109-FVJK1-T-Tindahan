ALTER TABLE ticket_orders ADD COLUMN IF NOT EXISTS qr_email_sent_at TIMESTAMP WITH TIME ZONE;
CREATE INDEX IF NOT EXISTS idx_ticket_orders_qr_email_sent_at ON ticket_orders(qr_email_sent_at);
