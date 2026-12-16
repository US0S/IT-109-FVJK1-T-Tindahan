ALTER TABLE ticket_orders
    ADD COLUMN unit_price_in_centavos INTEGER;

UPDATE ticket_orders
SET unit_price_in_centavos = (
    SELECT ticket_tier.price_in_centavos
    FROM ticket_tiers AS ticket_tier
    WHERE ticket_tier.id = ticket_orders.tier_id
);

ALTER TABLE ticket_orders
    ALTER COLUMN unit_price_in_centavos SET NOT NULL;
