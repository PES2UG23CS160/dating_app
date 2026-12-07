# Unfold monetization demo

## Run locally

Use a dedicated PostgreSQL database for demonstration data. Run the following from the repository root.

```sh
sh scripts/setup.sh
BUSINESS_DEMO=true docker compose up --build -d
docker compose ps
```

Open **http://localhost:5173** (or your configured WEB_PORT). Mailpit is available at **http://localhost:8025**. The main Compose file binds host ports to loopback. New installations generate separate database, JWT and OneID secrets. Existing installations without ONEID_SECRET use their existing JWT secret for claim fingerprints. Preserve that effective key when changing configurations or rotating session secrets. Back up the database and the identity key together.

APP_MODE=demo enables simulated charges, checkout and mobile verification. BUSINESS_DEMO=true additionally enables passwordless fictional partner and commercial-admin sessions. Use those only on an isolated database. Admins can change shared prices and listings. Keep that switch off for shared or public services. No card or payment-provider credentials are needed. PURCHASED_BOOKING_ENABLED defaults to false.

## Walkthrough

| Entry on welcome screen | Initial state |
| --- | --- |
| Try as Ananya / Dev | Separate accounts with 500 welcome Seeds on first access. Use two browser profiles for invitation → free reply → accept and start shared list → unlock chat. |
| DateLab demo accounts → Ira | Connected to Nikhil, with 430 complimentary Seeds and example consumption. |
| DateLab demo accounts → Nikhil | Same connection, zero available Seeds. Use this account to try an insufficient-balance action or recharge. |
| DateLab demo accounts → Fern | Verified, 500 complimentary Seeds. |
| Demo partner studio | Paper Fig Studio inventory, experience creation, image upload, slots, Drops, booking fulfillment, group offers and bids. |
| Demo monetization desk | Commercial analytics, pricing, approvals and advertising. Separate from dating safety moderation. |

Balances reflect later activity. Signing in again or resetting the original two-person dating demonstration does not replenish the wallet. Display names, venues, inventory, payments and settlements are fictional. Category photographs illustrate experiences.

1. Open Ira and Nikhil in separate browser profiles. Select **DateLab**, choose the same listing and select **Like & check Date Match** in each session. Recheck in the first session to reveal the match.
2. As Ira, choose an available slot, select Seeds with the slider and propose full or split payment. As Nikhil, refresh bookings and confirm. Each responsible payer can complete or fail their own simulated payment. The first split collection remains pending until the second succeeds.
3. Both participants can see the confirmed booking and QR. The studio can redeem the ticket after its start. Before the start either participant can cancel. Completed visits accept ratings.
4. Open the Seed balance in the header or **Open Seed wallet** in Profile. Choose a package, then explicitly simulate payment success or failure. An unused paid package can be refunded. The wallet shows recent movements, expirations, spending and the payer's savings.
5. For a normal account, register as an adult, verify email using Mailpit, consent and complete the profile. In the wallet request a mock OTP with a phone in international format. Enter the six-digit code displayed by the simulator. A successful first eligible claim credits exactly 500 Seeds. Password recovery uses a short-lived emailed token and revokes earlier sessions.
6. An independent provider can apply through Wallet and be approved by a commercial administrator. Approval converts that account to a dedicated provider account. Published experiences appear in DateLab after approval. An operator can verify a matching public package in the monetization desk. Fixtures have no asserted public-price comparisons.
7. Share a referral link from the wallet or a deal link from the listing. A campaign can use `?utm_campaign=campaign-name`. Referral rewards require a verified inviter, a first eligible welcome identity for the invitee, and an actual accepted connection. Operations can change the initial 15-Seed reward and three-reward lifetime limit.

## Accounting and migrations

| Migration | Responsibility |
| --- | --- |
| V7 | Wallets, append-only movements, credit lots, welcome claim fingerprints, mobile challenges, feature prices, recharge orders and conversation access. Existing conversations are grandfathered. |
| V8 | Providers, 20 Bengaluru experiences, inventory, mutual interest, bookings, split payments, reviews and discount policy. |
| V9 | Commercial roles, campaign events, referral controls, review queue, basic group commitments and reverse-booking bids. |
| V10 | Private planning preferences, comparison evidence, account recovery, provider applications, images and funding breakdowns. |
| V11 | Advanced discovery access, shared itineraries, normalized email constraint and campaign acquisition tracking. |
| V12 | Short-lived registration signals and additional preference constraints. |
| V13 | Scheduled inventory releases, optional mock liveness consent and verified simulated payment events. |
| V14 | Budgeted, provider-specific simulated partner rewards on completed visits. |
| V15 | Paid group thresholds, reserved group inventory, one active booking per pair and offer, and group-wide refunds. |

Flyway runs these after V1–V6 at startup. Preserve applied migration files and existing volumes. For staging or deployment, back up and rehearse the upgrade on a copy. The root Dockerfile serves React and Spring together. See deployment instructions in the main README for HTTPS, SMTP and PostgreSQL configuration.

Every credit belongs to a promotional, purchased or partner-funded lot. The balance is the sum of ledger movements for unexpired lots. Spring transactions serialize balance-changing actions on the wallet row. Debits consume eligible lots in expiry order. Returns append compensating entries to the original lot with the original expiry. SQL triggers reject updates and deletes of entries. Knowledge of an account ID, booking UUID or displayed balance gives no authority to spend another person's Seeds.

Invitation creation costs 30, creation of the actual matched shared list costs 20, and responding is free. The existing music, food, books and other themes share the same list creation path. Chat unlock costs 50 once for the pair. Advanced discovery costs 25 once per user and an itinerary costs 20 once per booking. Optional shared question cards cost 20 on successful proposal. Subsequent list turns, messages after unlock, consent, safety, recovery and account controls are free. Charged requests carry the displayed price and the server rejects stale prices.

Recharge packages are priced on the server. Orders snapshot quantity and paise. The simulator signs an order-specific outcome bound to its value. The callback verifies the HMAC, locks the order, records the event and credits a purchased lot only on the first successful transition. Order IDs, request IDs and terminal states make retries safe. The simulator is an in-process adapter. Real PSP integration will need a separate adapter verifying the provider's raw webhook payload and consulting the provider for reconciliation.

DateLab computes in integer paise. The promotional Seed cap is the smallest of available promotional Seeds, listing cap, percentage of checkout value and remaining margin after partner payout, estimated costs and minimum contribution, rounded down to whole rupees. Below-minimum bookings have no discount. Commercial admins can fund a simulated visit-reward pool. Redeeming a completed ticket issues the payer a partner-funded lot within that budget. Those credits can fund digital features or eligible bookings with that provider, subject to a separate checkout allowance. Purchased credits require the explicit feature flag. Checkout snapshots the price and funding allocation and rechecks eligibility at final payment. A ₹1,300 package with ₹1,100 payout, ₹50 estimated costs and a ₹50 minimum contribution permits at most 100 promotional Seeds at the default 10% cap.

Pair selection, mutual confirmation and payment are separate actions. Confirmation locks the slot and counts active inventory. A reservation lasts up to 15 minutes and ends no later than the booking deadline. Expired reservations immediately cease to consume capacity. A scheduled sweep reverses outstanding simulated collections. Final payment commits the booking and debits Seeds atomically. Gross booking value is the undiscounted Unfold checkout price. Gross commission is price less partner payout. Booking contribution subtracts platform-funded promotion and estimated processing costs. Purchased-credit redemption settles part of the payable amount. Recharge receipts are tracked separately from booking commission. Campaign revenue reflects deduplicated attributed demo clicks. These are operating metrics before tax, overhead and external settlement reconciliation.

## Privacy and retention

Only HMAC fingerprints of normalized email and verified phone and the claim timestamp remain in the welcome eligibility table. Account deletion detaches the wallet and leaves the minimal claim registry for the lifetime of the welcome program. Erase it when the program ends under the operator's approved retention policy. Changing the identity secret without migrating fingerprints breaks duplicate-claim detection. Shared devices and IP addresses never establish duplicate identity. Network/browser signals are day-keyed hashes with 24-hour retention and suspicious events expire after 30 days. The OTP challenge expires in five minutes and permits five attempts. Unverified challenges are purged after a day. The optional liveness demonstration collects consent and a timestamp without receiving any photo, video, government ID or biometric template. Mock checks and self-reported ages cannot establish unique real-world identity.

Contact checks run in the write transaction. The user can edit rejected text. Mutual contact sharing requires both participants' consent, can be revoked, and carries no additional charge. DateLab shows overlaps in private preferences. Providers see fulfillment references and offer requirements. Campaign placement uses catalogue context, viewer frequency and recorded interactions. Private messages and dating preferences are excluded.

## Delivery boundaries

Both participants select a Group Unlock offer and choose a slot starting after the group deadline. Checkout presents the conditional price, paid-pair minimum, deadline and refund terms. Each fully funded booking holds one inventory place and counts once. A partial split payment follows the usual reservation timeout. All held tickets confirm atomically when the minimum is reached. The price is then guaranteed for confirmed pairs. A pair may cancel before the visit, and the provider may cancel the entire offer before any visit starts. Missing the minimum triggers automatic refunds for the whole group, including restoration to the original Seed lots. Existing bookings from before V15 retain their original booking state.

Reverse Booking collects requirements and compares provider offers for specific slots. The requester can propose the offered slot after both people select the experience. Checkout uses the lowest eligible exclusive, Drop, group or provider price. Available fixture inventory spans 34 days after migration, with scheduled weekly Drop releases. Providers can publish later slots.

Commercial integrations remain simulated. Production work includes live mobile/liveness and payment providers, purchase and refund reconciliation, partner funding and settlement disbursement, fraud operations, ad-network contracts, partner inventory feeds, verification of commercial comparisons and jurisdiction-specific retention and payment review. Production mode keeps the existing dating flow free until these integrations are ready.

## Repeatable checks

Run the browser suite on an isolated stack using both Compose files, as described in the README. The test configuration enables commercial demos and the test moderator. The suite exercises the actual React interface, two independent sessions, signed recharge outcomes, retries, invalid signatures, balance restoration, last-slot contention, split expiration, referral activation, re-registration and partner boundaries. It uses the configured default prices. The following check inserts temporary fixtures in a transaction and rolls them back.

```sh
docker compose exec -T db psql -U unfold -d unfold -v ON_ERROR_STOP=1 < tests/ledger.sql
```
