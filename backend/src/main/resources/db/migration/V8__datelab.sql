CREATE TABLE experience_providers (
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY, name text UNIQUE NOT NULL,
 owner bigint UNIQUE REFERENCES accounts ON DELETE SET NULL
);
CREATE TABLE experiences (
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY, provider bigint REFERENCES experience_providers NOT NULL,
 title text NOT NULL, category text NOT NULL, location text NOT NULL, description text NOT NULL, minutes int NOT NULL CHECK(minutes>0),
 price int NOT NULL CHECK(price>0), payout int NOT NULL CHECK(payout>=0 AND payout<=price),
 listing_limit int NOT NULL CHECK(listing_limit>=0), accessible boolean NOT NULL DEFAULT false,
 published boolean NOT NULL DEFAULT false
);
CREATE TABLE experience_slots (
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY, experience bigint REFERENCES experiences NOT NULL,
 starts_at timestamptz NOT NULL,capacity int NOT NULL CHECK(capacity>0), drop_price int CHECK(drop_price>0),
 deadline timestamptz NOT NULL, CHECK(deadline<=starts_at)
);
CREATE INDEX slots_catalog ON experience_slots(experience,starts_at);
CREATE TABLE date_interest (conversation bigint REFERENCES conversations ON DELETE CASCADE,owner bigint REFERENCES accounts ON DELETE CASCADE,
 experience bigint REFERENCES experiences,PRIMARY KEY(conversation,owner,experience));
CREATE TABLE date_bookings (
 id uuid PRIMARY KEY,conversation bigint REFERENCES conversations ON DELETE SET NULL,
 payer bigint REFERENCES accounts ON DELETE SET NULL, guest bigint REFERENCES accounts ON DELETE SET NULL,
 slot bigint NOT NULL REFERENCES experience_slots,price int NOT NULL,payout int NOT NULL,fees int NOT NULL,seeds int NOT NULL,
 payable int NOT NULL,savings int NOT NULL,split boolean NOT NULL,
 status text NOT NULL CHECK(status IN ('proposed','pending','confirmed','cancelled','expired','completed')),
 expires_at timestamptz NOT NULL, redemption uuid NOT NULL UNIQUE, created_at timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX active_pair_slot ON date_bookings(conversation,slot) WHERE status IN ('proposed','pending','confirmed','completed');
CREATE INDEX reserved_slot ON date_bookings(slot,status,expires_at);
CREATE TABLE booking_payments(booking uuid REFERENCES date_bookings,owner bigint REFERENCES wallets,paise int NOT NULL CHECK(paise>=0),
 status text NOT NULL CHECK(status IN ('paid','refunded')),PRIMARY KEY(booking,owner));
CREATE TABLE booking_reviews(booking uuid REFERENCES date_bookings,owner bigint REFERENCES accounts ON DELETE CASCADE,
 stars int NOT NULL CHECK(stars BETWEEN 1 AND 5),PRIMARY KEY(booking,owner));
CREATE TABLE discount_rules(id int PRIMARY KEY CHECK(id=1),percent int NOT NULL CHECK(percent BETWEEN 0 AND 100),
 minimum int NOT NULL CHECK(minimum>=0), contribution int NOT NULL CHECK(contribution>=0),fees int NOT NULL CHECK(fees>=0));
INSERT INTO discount_rules VALUES(1,10,30000,3000,2000);
INSERT INTO experience_providers(name) VALUES ('Paper Fig Studio'),('Canopy Weekends'),('Lantern Playhouse'),('Indigo Field Club');
INSERT INTO experiences(provider,title,category,location,description,minutes,price,payout,listing_limit,accessible,published)
SELECT 1+(n-1)%4,title,category,location,description,60+30*(n%4),40000+n*5500,28000+n*4300,60+n*8,n%3<>0,true FROM
(VALUES
 (1,'Two cups on the wheel','Pottery','Indiranagar','Throw and glaze two small cups with a studio guide.'),
 (2,'Lake light watercolours','Painting','Ulsoor','Sketch the lake and mix a palette together.'),
 (3,'Acoustic courtyard','Music','Jayanagar','Two seats for a small acoustic set.'),
 (4,'Neon lanes','Bowling','Whitefield','Bowl two games with shoe hire included.'),
 (5,'The clockmaker’s study','Escape room','Koramangala','Solve a room of mechanical puzzles together.'),
 (6,'Twilight kart circuit','Go-karting','Sarjapur','A short safety briefing and two timed sessions.'),
 (7,'First-light ridge walk','Trekking','North Bengaluru','Join a guided morning walk and picnic.'),
 (8,'Moonlit matinee','Cinema','Yelahanka','Two deckchairs for an outdoor film.'),
 (9,'Fold a dumpling','Cooking','HSR Layout','Prepare fillings and fold a shared steamer basket.'),
 (10,'Sky atlas for two','Stargazing','North Bengaluru','Find seasonal constellations through a telescope.'),
 (11,'Block print postcards','Culture','Basavanagudi','Carve a motif and print postcards to take home.'),
 (12,'Carousel afternoon','Amusement','Mysuru Road','Spend an afternoon exploring a fictional fun park.'),
 (13,'Garden day retreat','Resort','Devanahalli','Relax in a shaded garden with a pool session.'),
 (14,'Pocket sketch walk','Budget','Cubbon Park','Practice quick sketches with a small guided group.'),
 (15,'Belay together','Adventure','Indiranagar','Learn basic climbing movement with an instructor.'),
 (16,'Bread and butter morning','Baking','Richmond Town','Bake a small loaf and make a flavoured butter.'),
 (17,'Co-op arcade','Gaming','JP Nagar','Explore a collection of cooperative tabletop games.'),
 (18,'Listening room','Music','Malleshwaram','Listen to a curated vinyl set and share favourites.'),
 (19,'Make a miniature garden','Workshop','Sadashivanagar','Plant a small terrarium to take home.'),
 (20,'After-hours gallery walk','Art','Shivajinagar','Follow a guide through a rotating print exhibition.')
) AS sample(n,title,category,location,description);
INSERT INTO experience_slots(experience,starts_at,capacity,drop_price,deadline)
SELECT id,date_trunc('day',now())+(d||' days')::interval+interval '11 hours',2+id%5,
 CASE WHEN d%7=0 THEN price-5000 END,date_trunc('day',now())+(d||' days')::interval+interval '9 hours'
 FROM experiences CROSS JOIN generate_series(2,35) d;
