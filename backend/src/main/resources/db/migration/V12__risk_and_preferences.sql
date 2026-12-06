CREATE TABLE registration_signals(owner bigint PRIMARY KEY REFERENCES accounts ON DELETE CASCADE,signal text NOT NULL,created_at timestamptz NOT NULL DEFAULT now());
CREATE INDEX signal_window ON registration_signals(signal,created_at);
ALTER TABLE date_preferences ADD COLUMN hour_start int CHECK(hour_start BETWEEN 0 AND 23);
ALTER TABLE date_preferences ADD COLUMN hour_end int CHECK(hour_end BETWEEN 0 AND 23);
ALTER TABLE date_preferences ADD COLUMN travel_km int CHECK(travel_km>=0);
ALTER TABLE date_preferences ADD COLUMN public_only boolean NOT NULL DEFAULT true;
ALTER TABLE date_preferences ADD COLUMN activity varchar(80) NOT NULL DEFAULT '';
ALTER TABLE experiences ADD COLUMN public_venue boolean NOT NULL DEFAULT true;
-- Approximate distance from the public central Bengaluru meeting point, fictional catalogue metadata.
ALTER TABLE experiences ADD COLUMN distance_km int CHECK(distance_km>=0);
UPDATE experiences SET distance_km=CASE location WHEN 'Devanahalli' THEN 37 WHEN 'Whitefield' THEN 21 WHEN 'North Bengaluru' THEN 25 WHEN 'Yelahanka' THEN 17 ELSE 7 END;
