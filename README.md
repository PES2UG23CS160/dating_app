# Unfold

**Find someone. Experience together. Remember forever.**  
An activity-first dating platform and sustainable relationship-experience ecosystem built with React/TypeScript, Spring Boot/JDBC, PostgreSQL 16, Flyway, and Docker Compose.

Instead of swiping or generic subscriptions, Unfold opens every connection through a collaborative list of six—across **music**, **food**, **quiet nights** (for introverts/low-social-battery connections), **books**, **films & shows**, and **games & hobbies**—and connects pairs to real-world Bengaluru date experiences through **Unfold Seeds**, **DateLab**, and non-intrusive **Sponsored** placements.

---

## Brand & Visual Identity

- **Palette**: Crimson (`#8B0D1D`), Rose Red (`#E63946`), Coral (`#FF7F8A`), Blush (`#FFE3E6`), and Cream (`#FFF9F7`) across [unfold.css](frontend/src/unfold.css) and [commerce.css](frontend/src/commerce.css).
- **Logo & App Icon**: Custom folded ribbon `U` + heart emblem in [Logo.tsx](frontend/src/Logo.tsx) and [icon.svg](frontend/public/icon.svg) paired with the lowercase `unfold.` wordmark.
- **Minimal Experience Touches**: Styled **Unfold Date Pass** QR redemption tickets for confirmed bookings, `"Six of six · Remember forever"` keepsake pills on completed lists, and clean editorial cards across **Discover**, **Our lists**, **DateLab**, **Seed wallet**, **Partner studio**, and **Monetization desk**.

---

## Quick Start (Local Docker Compose)

Prerequisite: Docker Desktop (running) or Docker Engine with Compose v2. No host Node, Java, Python, or external SMTP credentials are required.

```sh
sh scripts/setup.sh
BUSINESS_DEMO=true docker compose up --build -d
```

- **Application**: **http://localhost:5173**
- **Local Email Inbox (Mailpit)**: **http://localhost:8025**
- **Health Check**: `http://localhost:5173/api/health` → `{"status":"ok"}`

Use standard `docker compose up --build -d` (without `BUSINESS_DEMO=true`) if you want the consumer demo only, without passwordless **Demo partner studio** and **Demo monetization desk** buttons.

If port `5173` is already in use:

```sh
WEB_PORT=5174 APP_ORIGIN=http://localhost:5174 BUSINESS_DEMO=true docker compose up --build -d
```

Stop services while preserving PostgreSQL data:

```sh
docker compose down
```

> Do not use `down -v` for demo resets—it deletes the entire PostgreSQL volume, including normal accounts. Generated local secrets live in ignored `.env`; `.env.example` documents all configuration options. Host ports bind strictly to `127.0.0.1`, and PostgreSQL is not exposed to the host.

---

## Evaluator Walkthroughs & Demo Accounts

Use **two separate browser profiles** (or a normal window and a private/incognito window) when testing two-person interactions; two tabs in the same browser share session cookies.

### 1. Activity-First Matching Flow (`Ananya` & `Dev`)
1. In Window A, click **Try as Ananya** (receives 500 welcome Seeds on first login). Click **Reset demo** if needed to reset the Ananya/Dev demo pool.
2. In Window B, click **Try as Dev**.
3. **Ananya**: go to **My invitations → Post invitation** (30 Seeds; default prompt: *“Build a six-song playlist with me for a rainy Bengaluru evening.”*).
4. **Dev**: click **Refresh invitations → Add the first track** (free). Enter **Iktara** and a short note, then send.
5. **Ananya**: open **My invitations**, review Dev’s contribution, and click **Add track two & match** (20 Seeds) with **Mungaru Maleye**.
6. **Dev**: open **Our lists → Open our list**. Both attributed entries appear. Add **Baarishein** as track 3, click **Unlock chat for both · 50 Seeds** (one participant pays once for the pair; messages are free afterward), and send a message.
7. **Ananya**: refresh, reopen **Our lists** to see track 3 and unread-clearance behavior, and test **Unmatch** (both lose access while preserving report/block controls).

### 2. Seeds Wallet, DateLab & Business Roles
From the welcome screen (**DateLab demo accounts** and business buttons when `BUSINESS_DEMO=true`):

| Demo Entry | Initial State / Purpose |
|---|---|
| **Try as Ananya** / **Dev** | Isolated fictional dating pool; 500 welcome Seeds on first login |
| **Ira** (`DateLab demo accounts`) | Pre-connected to Nikhil; **430 complimentary Seeds** (70 consumed) |
| **Nikhil** (`DateLab demo accounts`) | Pre-connected to Ira; **0 Seeds** (for testing insufficient-balance prompts & recharges) |
| **Fern** (`DateLab demo accounts`) | Verified account with **500 complimentary Seeds** |
| **Demo partner studio** | Role-isolated **Paper Fig Studio** dashboard (listings, images, slots, Drops, Group Unlock, Reverse Booking bids, QR ticket redemption, simulated payouts) |
| **Demo monetization desk** | Role-isolated commercial admin dashboard (analytics, contribution margins, dynamic pricing, packages, discount rules, approvals, risk signals, ad campaigns) |

### 3. Normal Signup, Email Verification & OneID
Choose **Make a beginning**, enter an adult birth date (18–100), email, and password (10–72 UTF-8 bytes). Open **http://localhost:8025** (Mailpit) to follow the 1-hour verification link, accept consent, and complete your Bengaluru profile. Then open **Seed wallet** to test mock mobile OTP verification and receive **500 complimentary Seeds**. Deleting an account and re-registering with the same normalized email or verified phone will not mint another welcome reward.

---

## Monetization Ecosystem & Architecture

For full accounting rules, margin formulas, retention policies, and workflows, see [docs/monetization.md](docs/monetization.md).

### 1. Unfold Seeds & Feature Consumption
- **1 Seed = ₹1** discount value on eligible DateLab bookings.
- **Ledger Integrity**: `wallets`, `seed_lots` (`promotional`, `purchased`, `partner`), and append-only `seed_entries` backed by PostgreSQL triggers (`immutable_entries`) that reject `UPDATE`/`DELETE`. Wallet balance is derived from unexpired lots (`seed_balances` view).
- **Concurrency & Rollback**: Balance-changing operations lock the wallet row (`FOR UPDATE`). Failed operations, validation errors, or duplicate idempotent retries never double-charge.
- **Insufficient Balance UX**: Prevents feature activation, displays current vs. required Seeds, preserves user drafts/conversations, and offers direct navigation to OneID verification or wallet recharge.

| Feature | Seed Cost | Notes |
|---|---|---|
| Create profile & limited discovery | Free | Adult & preference checks enforced |
| Respond to invitation | Free | One private contribution per invitation |
| Reporting, blocking, consent & account controls | Free | Safety & privacy always free |
| Send connection invitation | **30** | Configurable in `feature_prices` |
| Initiate matched shared list (music, food, books, etc.) | **20** | Charged once on match creation |
| Unlock conversation after mutual acceptance | **50** | Paid once by either participant; messages free |
| Additional collaborative question cards | **20** | Charged once per conversation on proposal |
| Advanced discovery filters | **25** | One-time per user (`discovery_access`) |
| Personalized date itinerary | **20** | One-time per confirmed booking |

### 2. Simulated Seed Recharges
- **Packages**: `Starter` (99 Seeds / ₹99), `Growth` (299 Seeds / ₹299), `Bloom` (599 Seeds / ₹599), `Flourish` (999 Seeds / ₹999).
- **Payment Flow**: Server-generated orders (`recharge_orders`), HMAC-SHA256 outcome signatures (`SimulatedPayments`), verified webhook endpoint (`POST /api/seeds/events`), idempotent `request_id` and `payment_events` tracking, failed-payment handling without wallet credit, and full refunds on unused packs. Payment secrets never reach the browser.
- `PURCHASED_BOOKING_ENABLED` defaults to `false` to gate purchased-credit redemption on DateLab behind a feature flag until regulatory review.

### 3. OneID & Connect Guard
- **OneID**: Email verification + mock mobile OTP (5-min expiry, max 5 attempts, 1-min cooldown) + optional consent-based mock liveness timestamp (`mock_liveness_at` without storing selfies/biometrics/IDs).
- **Duplicate Reward Prevention**: Persistent `welcome_claims` stores only HMAC digests of normalized email and verified phone so account deletion + re-registration cannot re-claim 500 Seeds. Shared IP/browser signals log day-keyed non-accusatory `risk_events` (`registration_signals` purged after 24h) without automatically blocking legitimate shared devices.
- **Connect Guard**: [ContactGuard.java](backend/src/main/java/com/unfold/ContactGuard.java) validates profile fields, invitations, list items/notes, reverse requests, card answers, and unconsented chat messages against phone numbers (digits, spaced/punctuated, or written in words), emails (including `[at]`/`[dot]` and `at`/`dot` obfuscation), handles (`@`, `ig:`, `sc:`, `tg:`), and external social links—while allowing ordinary numbers, book/film titles, and permitted Spotify/Goodreads activity URLs. Connected pairs can toggle mutual-consent contact sharing at no cost.

### 4. DateLab, Best-Value Pricing & Contextual Advertising
- **Catalogue**: 20 fictional Bengaluru experiences (`V8__datelab.sql`) across Pottery, Painting, Music, Bowling, Escape rooms, Go-karting, Trekking, Outdoor cinema, Cooking/Baking, Stargazing, Culture, Amusement, Resorts, Adventure, Gaming, Art, and Budget categories, with search/budget/category/date filters.
- **Mutual Planning**: Private preference inputs reveal only mutually overlapping recommendations (`Planning.java`), Date Match reveals mutual experience picks, and proposals require partner confirmation before slot lock (15-min reservation TTL, automatic scheduled expiration sweep in `DateLab.java`).
- **Profitability Engine (Integer Paise)**: Server computes `cap(price, payout, fees, margin, percent, minimum, limit, balance)` so promotional discounts (default 10% cap) never breach `price - payout - fees - minimum_contribution`.
- **Pricing Tiers**: **Unfold Exclusives**, weekly **Unfold Drops** (`release_at` + `drop_price`), **Group Unlock** pair commitments, and **Reverse Booking (Name Your Date)** provider bids. Checkout applies the lowest eligible verified price above partner payout, supports full or split equal payments, generates a QR **Unfold Date Pass**, and supports pre-start cancellations with Seed restoration.
- **Contextual Advertising**: Reusable `<Sponsored>` component displayed in DateLab and Discovery’s sidebar (never in private chat, never using private messages or relationship preferences). Tracks deduplicated impressions, clicks, CTR, attributed bookings, and revenue within daily frequency caps.

---

## Database Migrations & Configuration

Flyway runs migrations `V1`–`V14` automatically on startup (`backend/src/main/resources/db/migration/`):

| Migrations | Scope |
|---|---|
| `V1`–`V6` | Accounts, profiles, sessions, safety/moderation, invitation lists, 6 themes, `@username` handles, conversation read state |
| `V7` | Wallets, `seed_lots`, append-only `seed_entries`, `seed_balances`, `welcome_claims`, `oneid`, `feature_prices`, `recharge_packages`, `recharge_orders`, `contact_consents` |
| `V8` | `experience_providers`, 20 Bengaluru `experiences`, `experience_slots`, `date_interest`, `date_bookings`, `booking_payments`, `booking_reviews`, `discount_rules` |
| `V9` | `commercial_roles`, `ad_campaigns`, `ad_events`, `referral_codes`, `referrals`, `referral_policy`, `group_offers`, `group_commitments`, `reverse_requests`, `provider_bids`, `verification_reviews`, `risk_events` |
| `V10`–`V14` | `date_preferences`, `price_comparisons`, `recovery_tokens`, `partner_applications`, `sponsorship_requests`, `discovery_access`, `date_itineraries`, `acquisition_sources`, `registration_signals`, scheduled Drop `release_at`, `payment_events`, `partner_reward_pools` |

Key environment variables (see [.env.example](.env.example)):

- `DB_PASSWORD`, `JWT_SECRET` (≥44 chars), `ONEID_SECRET` (falls back to `JWT_SECRET`)
- `APP_MODE` (`demo` | `pilot` | `production`), `APP_ORIGIN`, `COOKIE_SECURE`
- `BUSINESS_DEMO` (`false` default; enables passwordless partner/admin demo sign-in only when `true` in `demo` mode)
- `PURCHASED_BOOKING_ENABLED` (`false` default; gates purchased Seed redemption at DateLab checkout)
- `ADMIN_EMAIL`, `SUPPORT_EMAIL`, `SMTP_HOST`, `SMTP_PORT`, `SMTP_USER`, `SMTP_PASSWORD`, `SMTP_AUTH`, `SMTP_TLS`, `SMTP_FROM`

---

## Implemented Features vs. Future Production Integrations

- **Implemented & Verified**: Full dating list/chat workflow, OneID mock OTP & liveness consent, persistent duplicate welcome-reward prevention, append-only Seed ledger, feature consumption & insufficient-Seed UX, simulated recharge orders/webhooks/refunds, Connect Guard + mutual sharing, DateLab 20-listing catalogue, mutual preference overlaps, Date Match, margin-capped Seed checkout, split payments, expiration reversal, QR Date Pass, Partner Studio, Monetization Desk, Group Unlock, Reverse Booking bids, referrals, and frequency-capped contextual `Sponsored` cards.
- **Future Production Integrations**: Live payment gateway adapter (e.g. Razorpay order/webhook reconciliation), live SMS OTP & third-party selfie/liveness verification, signed commercial partner agreements & automated payout disbursements, live comparison scraping/verification, production ad-network contracts, push notifications, GPS distance calculation, and real-time typing indicators.

---

## Safety & Moderation

Set `ADMIN_EMAIL` to a verified normal account email, recreate the backend, and verify via Mailpit:

```sh
ADMIN_EMAIL=moderator@example.test docker compose up -d backend
```

Moderators access **Moderation** (`GET /api/admin`) to review reports, dismiss reports, hide reported invitations, or suspend/restore accounts (audited in `audit`; non-moderators receive `403`). Accounts in `commercial_roles` (`partner`, `demo_admin`) are blocked at Spring Security filter level ([SecurityConfig.java](backend/src/main/java/com/unfold/SecurityConfig.java)) from accessing `/api/lists/**`, `/api/conversations/**`, `/api/profiles/**`, and `/api/admin/**`.

---

## Verification & Automated Tests

### Unit Tests & Frontend Build
```sh
cd frontend && npm run build
cd ../backend && mvn -B test
```
Runs TypeScript + Vite production bundling (`frontend/dist`) and 9 JUnit tests (`ProductionConfigTest`, `AuthTest`, `MonetizationTest`) covering production config guards, auth/pilot validation, margin-capped Seed discounts, and `ContactGuard` edge cases.

### PostgreSQL Ledger & Trigger Check
```sh
docker compose exec -T db psql -U unfold -d unfold -v ON_ERROR_STOP=1 < tests/ledger.sql
```
Verifies expired promotional lots cannot be spent and `seed_entries` rejects updates/deletes via SQL triggers (runs inside a rolled-back transaction).

### End-to-End Browser Suite (Chromium + Playwright)
```sh
# Stop any default compose stack first if using default ports 5173/8025, or pass WEB_PORT/APP_ORIGIN overrides.
docker compose -p unfold-seeds-test -f compose.yaml -f compose.test.yaml up --build -d mailpit db backend frontend
docker compose -p unfold-seeds-test -f compose.yaml -f compose.test.yaml run --build --rm --no-deps verify
```
Executes [journey.cjs](tests/journey.cjs), [commerce.cjs](tests/commerce.cjs), and [business.cjs](tests/business.cjs), outputting `docs/verification/results.json` (**26 passed checks**) and mobile/desktop screenshots in `docs/verification/`.

---

## Source Map & Key Routes

- **Frontend**: [App.tsx](frontend/src/App.tsx), [Logo.tsx](frontend/src/Logo.tsx), [Commerce.tsx](frontend/src/Commerce.tsx), [Business.tsx](frontend/src/Business.tsx), [Conversation.tsx](frontend/src/Conversation.tsx), [ProfileEditor.tsx](frontend/src/ProfileEditor.tsx), [Pilot.tsx](frontend/src/Pilot.tsx), [themes.ts](frontend/src/themes.ts), [unfold.css](frontend/src/unfold.css), [commerce.css](frontend/src/commerce.css), [nginx.conf](frontend/nginx.conf).
- **Backend**: [Api.java](backend/src/main/java/com/unfold/Api.java), [Auth.java](backend/src/main/java/com/unfold/Auth.java), [Lists.java](backend/src/main/java/com/unfold/Lists.java), [Chat.java](backend/src/main/java/com/unfold/Chat.java), [Seeds.java](backend/src/main/java/com/unfold/Seeds.java), [SeedWallet.java](backend/src/main/java/com/unfold/SeedWallet.java), [CommerceProviders.java](backend/src/main/java/com/unfold/CommerceProviders.java), [ContactGuard.java](backend/src/main/java/com/unfold/ContactGuard.java), [DateLab.java](backend/src/main/java/com/unfold/DateLab.java), [Planning.java](backend/src/main/java/com/unfold/Planning.java), [Operations.java](backend/src/main/java/com/unfold/Operations.java), [BusinessManagement.java](backend/src/main/java/com/unfold/BusinessManagement.java), [Demo.java](backend/src/main/java/com/unfold/Demo.java), [CommerceDemo.java](backend/src/main/java/com/unfold/CommerceDemo.java), [SecurityConfig.java](backend/src/main/java/com/unfold/SecurityConfig.java), [ProductionConfig.java](backend/src/main/java/com/unfold/ProductionConfig.java).

| Route | Purpose |
|---|---|
| `POST /api/auth/register`, `/login`, `/verify`, `/recover`, `/reset` | Account signup, login, email verification & password reset |
| `GET /api/me`; `PUT /api/me/profile`; `DELETE /api/me` | Private profile, preferences & account deletion |
| `GET /api/lists/discover`, `/search`, `/advanced`, `/mine` | Invitation discovery, `@username` search, paid filters & inbox |
| `POST /api/lists/invitations`, `/replies/{id}/accept`, `/{id}/entries` | Invitation creation (30 Seeds), atomic match (20 Seeds) & turns |
| `POST /api/conversations/{id}/unlock`, `/messages`, `/sharing`, `/unmatch` | Chat unlock (50 Seeds), messaging, contact consent & unmatch |
| `GET /api/seeds`; `POST /api/seeds/challenge`, `/verify`, `/orders`, `/events` | Wallet overview, OneID mock OTP & simulated recharges/webhooks |
| `GET /api/datelab`, `/quote/{slot}`, `/bookings`; `POST /api/datelab/proposals` | DateLab catalogue, margin-capped quotes, bookings, QR & itineraries |
| `GET/POST /api/planning/{c}/preferences`, `/recommendations`, `/groups`, `/requests` | Mutual preferences, Group Unlock & Reverse Booking |
| `GET/POST /api/business/**` | Partner Studio, Monetization Desk & contextual ad placements |
| `GET/POST /api/admin/**` | Verified moderator-only safety actions |

---

## Deployment

The root [Dockerfile](Dockerfile) builds a single production container bundling the compiled React app (`src/main/resources/static`) with the Spring Boot API, listens on `PORT` (default `8080`), runs Flyway migrations on startup, and probes `/api/health` against PostgreSQL.

- **Production Render Blueprint**: Select `deploy/render-production.yaml` when creating a Render Blueprint (uses a paid plan because Render blocks outbound SMTP ports 465/587 on free web services). Supply managed PostgreSQL (`DB_URL`, `DB_USER`, `DB_PASSWORD`), public HTTPS `APP_ORIGIN`, `ADMIN_EMAIL`, `SUPPORT_EMAIL`, and authenticated STARTTLS SMTP credentials (`SMTP_HOST`, `SMTP_USER`, `SMTP_PASSWORD`, `SMTP_FROM`). `ProductionConfig` refuses to start in `production` mode if any of these are missing.
- **Evaluator Demo Render Blueprint**: Root `render.yaml` deploys an isolated demo service (`APP_MODE=demo`, `COOKIE_SECURE=true`) on the free tier. `BUSINESS_DEMO` defaults to `false`; enable `BUSINESS_DEMO=true` only on an isolated demo database.
- **Generic Container Host**: Build with `docker build -t unfold:local .`, run behind HTTPS on `PORT`, attach a backed-up managed PostgreSQL database, and keep `JWT_SECRET` and `ONEID_SECRET` stable across restarts.
- **Native Local Development**: Node 22 (`cd frontend && npm ci && npm run dev`) + Java 25 & Maven 3.9 (`cd backend && mvn spring-boot:run`), with Vite proxying `/api` to `localhost:8080`.

---

## Third-Party Components & Limitations

React, TypeScript, Vite, Tailwind CSS (base styles), Lucide icons, `qrcode.react`; Spring Boot/Security/JDBC/Mail/WebSocket, Nimbus JWT, BCrypt, Flyway; PostgreSQL 16, Nginx, Eclipse Temurin/Maven, Docker Compose; Mailpit for local mail; Playwright and Chromium for browser verification. Demo portraits and DateLab category photographs are illustrative Unsplash images—not real members or live commercial venues.
