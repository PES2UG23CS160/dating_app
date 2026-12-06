INSERT INTO feature_prices VALUES ('advanced_discovery',25),('itinerary',20);
CREATE TABLE discovery_access(owner bigint PRIMARY KEY REFERENCES accounts ON DELETE CASCADE);
CREATE TABLE date_itineraries(booking uuid PRIMARY KEY REFERENCES date_bookings,plan text NOT NULL);
CREATE UNIQUE INDEX normalized_email ON accounts(lower(trim(email)));
CREATE TABLE acquisition_sources(owner bigint PRIMARY KEY REFERENCES accounts ON DELETE CASCADE,campaign varchar(80) NOT NULL);
