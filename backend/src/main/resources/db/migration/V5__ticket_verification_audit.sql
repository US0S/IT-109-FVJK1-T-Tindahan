ALTER TABLE ticket_orders
    ADD COLUMN used_by UUID REFERENCES users(id);
