ALTER TABLE experience_slots ADD COLUMN release_at timestamptz NOT NULL DEFAULT now();
UPDATE experience_slots SET release_at=greatest(now(),date_trunc('week',starts_at)-interval '7 days') WHERE drop_price IS NOT NULL;
ALTER TABLE oneid ADD COLUMN mock_liveness_at timestamptz;
CREATE TABLE payment_events(order_id uuid NOT NULL REFERENCES recharge_orders,event_type text NOT NULL,received_at timestamptz DEFAULT now(),PRIMARY KEY(order_id,event_type));
