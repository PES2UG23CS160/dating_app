CREATE TABLE wallets (
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 owner bigint UNIQUE REFERENCES accounts ON DELETE SET NULL
);
CREATE TABLE seed_lots (
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 wallet bigint NOT NULL REFERENCES wallets,
 kind text NOT NULL CHECK(kind IN ('promotional','purchased','partner')),
 expires_at timestamptz
);
CREATE INDEX seed_lots_wallet ON seed_lots(wallet);
CREATE TABLE seed_entries (
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 lot bigint NOT NULL REFERENCES seed_lots,
 delta integer NOT NULL CHECK(delta<>0),
 reason text NOT NULL,
 reference text NOT NULL,
 created_at timestamptz NOT NULL DEFAULT now(),
 UNIQUE(lot,reference)
);
CREATE FUNCTION immutable_entry() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN RAISE EXCEPTION 'financial entries are append-only'; END $$;
CREATE TRIGGER immutable_entries BEFORE UPDATE OR DELETE ON seed_entries FOR EACH ROW EXECUTE FUNCTION immutable_entry();
CREATE VIEW seed_balances AS SELECT l.*,sum(e.delta)::int AS remaining FROM seed_lots l JOIN seed_entries e ON e.lot=l.id GROUP BY l.id;
CREATE TABLE welcome_claims (
 email_digest text PRIMARY KEY, phone_digest text UNIQUE NOT NULL, claimed_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE oneid (
 owner bigint PRIMARY KEY REFERENCES accounts ON DELETE CASCADE,
 phone_digest text NOT NULL, challenge text NOT NULL, expires_at timestamptz NOT NULL,
 attempts int NOT NULL DEFAULT 0, verified boolean NOT NULL DEFAULT false
);
CREATE UNIQUE INDEX verified_phone ON oneid(phone_digest) WHERE verified;
CREATE TABLE feature_prices(feature text PRIMARY KEY, seeds int NOT NULL CHECK(seeds BETWEEN 0 AND 10000));
INSERT INTO feature_prices VALUES ('invitation',30),('shared_list',20),('conversation',50),('activity',20);
CREATE TABLE recharge_packages(name text PRIMARY KEY,seeds int NOT NULL CHECK(seeds>0),paise int NOT NULL CHECK(paise>0));
INSERT INTO recharge_packages VALUES ('Starter',99,9900),('Growth',299,29900),('Bloom',599,59900),('Flourish',999,99900);
CREATE TABLE recharge_orders (
 id uuid PRIMARY KEY,wallet bigint NOT NULL REFERENCES wallets,request_id uuid NOT NULL,
 seeds int NOT NULL,paise int NOT NULL,status text NOT NULL DEFAULT 'pending' CHECK(status IN ('pending','paid','failed','refunded')),
 lot bigint REFERENCES seed_lots,created_at timestamptz DEFAULT now(), UNIQUE(wallet,request_id)
);
ALTER TABLE conversations ADD COLUMN unlocked boolean NOT NULL DEFAULT true;
ALTER TABLE conversations ALTER COLUMN unlocked SET DEFAULT false;
CREATE TABLE contact_consents (conversation bigint REFERENCES conversations ON DELETE CASCADE,owner bigint REFERENCES accounts ON DELETE CASCADE,PRIMARY KEY(conversation,owner));
ALTER TABLE list_invitations ADD COLUMN request_id uuid;
CREATE UNIQUE INDEX invitation_request ON list_invitations(author,request_id);
