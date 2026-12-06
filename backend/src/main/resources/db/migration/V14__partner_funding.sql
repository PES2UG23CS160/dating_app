ALTER TABLE seed_lots ADD COLUMN funding_provider bigint REFERENCES experience_providers;
CREATE TABLE partner_reward_pools (
 provider bigint PRIMARY KEY REFERENCES experience_providers,
 budget int NOT NULL CHECK(budget BETWEEN 0 AND 1000000),
 per_visit int NOT NULL CHECK(per_visit BETWEEN 0 AND 500),
 issued int NOT NULL DEFAULT 0 CHECK(issued>=0 AND issued<=budget)
);
CREATE TABLE partner_rewards(booking uuid PRIMARY KEY REFERENCES date_bookings,lot bigint UNIQUE NOT NULL REFERENCES seed_lots);
