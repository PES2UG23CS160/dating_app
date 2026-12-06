CREATE TABLE commercial_roles(owner bigint PRIMARY KEY REFERENCES accounts ON DELETE CASCADE,role text NOT NULL CHECK(role IN ('partner','demo_admin')));
CREATE TABLE ad_campaigns(id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,experience bigint REFERENCES experiences NOT NULL,
 title varchar(100) NOT NULL,starts_at timestamptz NOT NULL,ends_at timestamptz NOT NULL,frequency int NOT NULL CHECK(frequency BETWEEN 1 AND 10),
 click_paise int NOT NULL CHECK(click_paise BETWEEN 0 AND 100000),enabled boolean NOT NULL DEFAULT true,CHECK(ends_at>starts_at));
CREATE TABLE ad_events(id uuid PRIMARY KEY,campaign bigint NOT NULL REFERENCES ad_campaigns,wallet bigint NOT NULL REFERENCES wallets,
 shown_at timestamptz DEFAULT now(),impressed_at timestamptz,clicked_at timestamptz,booking uuid UNIQUE REFERENCES date_bookings);
CREATE INDEX ad_frequency ON ad_events(wallet,campaign,shown_at);
INSERT INTO ad_campaigns(experience,title,starts_at,ends_at,frequency,click_paise) VALUES(1,'A studio afternoon for two',now(),now()+interval '35 days',2,150);
CREATE TABLE referral_codes(owner bigint PRIMARY KEY REFERENCES accounts ON DELETE CASCADE,code uuid UNIQUE NOT NULL);
CREATE TABLE referrals(invitee bigint PRIMARY KEY REFERENCES accounts ON DELETE CASCADE,inviter bigint REFERENCES accounts ON DELETE SET NULL,
 rewarded boolean NOT NULL DEFAULT false,CHECK(invitee<>inviter));
CREATE TABLE referral_policy(id int PRIMARY KEY CHECK(id=1),seeds int CHECK(seeds BETWEEN 0 AND 100),maximum int CHECK(maximum BETWEEN 0 AND 100));
INSERT INTO referral_policy VALUES(1,15,3);
ALTER TABLE oneid ADD COLUMN eligible boolean NOT NULL DEFAULT false;
CREATE TABLE group_offers(id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,experience bigint NOT NULL REFERENCES experiences,threshold int NOT NULL CHECK(threshold>=2),
 price int NOT NULL CHECK(price>0),deadline timestamptz NOT NULL);
CREATE TABLE group_commitments(offer bigint REFERENCES group_offers,conversation bigint REFERENCES conversations ON DELETE CASCADE,owner bigint REFERENCES accounts ON DELETE CASCADE,PRIMARY KEY(offer,conversation,owner));
CREATE TABLE reverse_requests(id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,owner bigint REFERENCES accounts ON DELETE CASCADE,category varchar(60) NOT NULL,
 location varchar(80) NOT NULL,budget int NOT NULL CHECK(budget>0),preferred date NOT NULL,requirements varchar(300) NOT NULL);
CREATE TABLE provider_bids(request bigint REFERENCES reverse_requests ON DELETE CASCADE,provider bigint REFERENCES experience_providers,
 slot bigint NOT NULL REFERENCES experience_slots,price int NOT NULL CHECK(price>0),inclusions varchar(200) NOT NULL,PRIMARY KEY(request,provider));
CREATE TABLE verification_reviews(owner bigint PRIMARY KEY REFERENCES accounts ON DELETE CASCADE,status text NOT NULL CHECK(status IN ('requested','reviewed')),updated_at timestamptz DEFAULT now());
CREATE TABLE risk_events(id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,owner bigint REFERENCES accounts ON DELETE SET NULL,reason text NOT NULL,created_at timestamptz DEFAULT now());
