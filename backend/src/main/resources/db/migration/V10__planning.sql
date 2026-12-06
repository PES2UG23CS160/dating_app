CREATE TABLE date_preferences(conversation bigint REFERENCES conversations ON DELETE CASCADE,owner bigint REFERENCES accounts ON DELETE CASCADE,
 category text NOT NULL DEFAULT '',budget int NOT NULL CHECK(budget>=0),area text NOT NULL DEFAULT '',day date,
 step_free boolean NOT NULL,PRIMARY KEY(conversation,owner));
CREATE TABLE price_comparisons(experience bigint PRIMARY KEY REFERENCES experiences,reference_price int NOT NULL CHECK(reference_price>0),
 source text NOT NULL,package_details text NOT NULL,verified_at timestamptz NOT NULL);
CREATE TABLE recovery_tokens(owner bigint PRIMARY KEY REFERENCES accounts ON DELETE CASCADE,token uuid UNIQUE NOT NULL,expires_at timestamptz NOT NULL);
CREATE TABLE partner_applications(owner bigint PRIMARY KEY REFERENCES accounts ON DELETE CASCADE,studio varchar(80) NOT NULL UNIQUE,status text NOT NULL DEFAULT 'pending');
CREATE TABLE sponsorship_requests(provider bigint REFERENCES experience_providers,experience bigint REFERENCES experiences,PRIMARY KEY(provider,experience));
ALTER TABLE experiences ADD COLUMN image bytea;
ALTER TABLE experiences ADD COLUMN image_type text;
ALTER TABLE discount_rules ADD COLUMN promo_days int NOT NULL DEFAULT 180 CHECK(promo_days BETWEEN 1 AND 3650);
ALTER TABLE discount_rules ADD COLUMN partner_allowance int NOT NULL DEFAULT 0 CHECK(partner_allowance>=0);
ALTER TABLE date_bookings ADD COLUMN promotional int NOT NULL DEFAULT 0;
ALTER TABLE date_bookings ADD COLUMN partner_funded int NOT NULL DEFAULT 0;
ALTER TABLE date_bookings ADD COLUMN purchased int NOT NULL DEFAULT 0;
UPDATE date_bookings SET promotional=seeds;
