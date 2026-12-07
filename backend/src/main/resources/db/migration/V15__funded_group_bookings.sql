ALTER TABLE group_offers ADD COLUMN state text NOT NULL DEFAULT 'collecting'
    CHECK (state IN ('collecting','unlocked','expired','cancelled'));
ALTER TABLE date_bookings ADD COLUMN group_offer bigint REFERENCES group_offers;
ALTER TABLE date_bookings DROP CONSTRAINT date_bookings_status_check;
ALTER TABLE date_bookings ADD CHECK (status IN ('proposed','pending','group_pending','confirmed','completed','expired','cancelled'));
CREATE UNIQUE INDEX one_group_booking_per_pair ON date_bookings(group_offer,conversation)
    WHERE group_offer IS NOT NULL AND status IN ('proposed','pending','group_pending','confirmed','completed');
DROP INDEX active_pair_slot;
CREATE UNIQUE INDEX active_pair_slot ON date_bookings(conversation,slot)
    WHERE status IN ('proposed','pending','group_pending','confirmed','completed');
CREATE VIEW group_progress AS SELECT g.*, (SELECT count(*) FROM date_bookings b WHERE b.group_offer=g.id
    AND b.status IN ('group_pending','confirmed','completed')) AS pairs FROM group_offers g;
