# Unfold — Technical Specification & Architecture Guide

**Find someone. Experience together. Remember forever.**  
Unfold is an activity-first dating platform and sustainable relationship-experience ecosystem built with **React 19 + TypeScript**, **Spring Boot 3.5 (Java 25) + JDBC**, **PostgreSQL 16 + Flyway**, and **Docker Compose**.

Instead of swiping or monthly subscriptions, Unfold pairs every match with a collaborative six-item list (across **music**, **food**, **quiet nights**, **books**, **films & shows**, and **games & hobbies**) and monetizes through three aligned streams: **Unfold Seeds** (pay-as-you-use credits), **DateLab** (commission-based two-person date booking marketplace), and frequency-capped **Sponsored** placements.

---

## Table of Contents

1. [High-Level Design (HLD)](#1-high-level-design-hld)
2. [Low-Level Design (LLD)](#2-low-level-design-lld)
3. [Database Architecture & Schema (`V1`–`V14`)](#3-database-architecture--schema-v1v14)
4. [REST API & WebSocket Specification](#4-rest-api--websocket-specification)
5. [Frontend Architecture & Design System](#5-frontend-architecture--design-system)
6. [Configuration & Environment Variables](#6-configuration--environment-variables)
7. [Local Setup & Demo Walkthroughs](#7-local-setup--demo-walkthroughs)
8. [Verification & Automated Test Suite](#8-verification--automated-test-suite)
9. [Deployment & Production Boundaries](#9-deployment--production-boundaries)
10. [Source Map & Third-Party Components](#10-source-map--third-party-components)

---

## 1. High-Level Design (HLD)

### 1.1 System Topology

Unfold supports two deployment topologies from the same codebase:

```mermaid
flowchart TD
    Browser["Browser / Mobile Web (React 19 SPA)"]
    subgraph LocalCompose["Local Development Topology (compose.yaml)"]
        Nginx["Nginx Alpine (:5173 -> :80)\nNo-store index.html + Immutable /assets/"]
        ApiLocal["Spring Boot API (:8080)\nSecurityFilterChain + JDBC + WebSocket"]
        DbLocal[("PostgreSQL 16 (:5432)\nFlyway V1-V14 + Triggers")]
        Mailpit["Mailpit SMTP/UI (:1025 / :8025)"]
    end
    subgraph ProdImage["Single-Container Production Topology (Dockerfile)"]
        ApiProd["Spring Boot API + Static SPA (:PORT 8080)\nsrc/main/resources/static"]
        DbProd[("Managed PostgreSQL (SSL)\nBackups + Flyway V1-V14")]
        SmtpProd["External STARTTLS SMTP (:587)"]
    end

    Browser -->|"HTTPS / HTTP"| Nginx
    Nginx -->|"/api/** & /ws (burst=100, 40r/s)"| ApiLocal
    ApiLocal --> DbLocal
    ApiLocal -->|"Verification & Recovery Mail"| Mailpit

    Browser -->|"HTTPS (Single Origin)"| ApiProd
    ApiProd --> DbProd
    ApiProd --> SmtpProd
```

### 1.2 Technology Stack

| Layer | Technology & Version | Responsibility |
|---|---|---|
| **Frontend** | React `19.0.0`, TypeScript `5.7.3`, Vite `6.4.6`, Tailwind CSS `4.0.15`, `lucide-react` `0.468.0`, `qrcode.react` `4.2.0` | Responsive SPA, QR Date Pass generation, CSRF-protected API client, WebSocket + polling sync |
| **Reverse Proxy (Local)** | Nginx `alpine` ([frontend/nginx.conf](frontend/nginx.conf)) | Rate-limits `/api/` (`40r/s`, `burst=100`), proxies `/ws`, sets CSP & cache-control headers |
| **Backend API** | Spring Boot `3.5.16`, Java `25`, Spring Security, OAuth2 Resource Server (Nimbus HS256 JWT), Spring JDBC (`JdbcTemplate`), Spring WebSocket, Spring Mail | Transactional REST endpoints, role isolation, ledger/booking state machines, scheduled sweeps |
| **Database & Migrations** | PostgreSQL `16-alpine`, Flyway `11.7.2` (`flyway-core`, `flyway-database-postgresql`) | Relational data, row-level locking (`FOR UPDATE`), partial unique indexes, append-only triggers |
| **Local Testing & Mail** | Mailpit `v1.27`, Playwright `1.58.2` + Chromium, JUnit 5 + Mockito | Local email capture, 2-context browser E2E, SQL trigger verification, unit tests |

### 1.3 Operating Modes & Startup Guards

Configured via `APP_MODE` (`demo`, `pilot`, `production`) and feature switches in [application.properties](backend/src/main/resources/application.properties):

| Setting | Behavior & Enforcement |
|---|---|
| `APP_MODE=demo` | Enables email/password auth, demo accounts (`Ananya`/`Dev`, `Ira`/`Nikhil`/`Fern`), simulated OneID OTP/liveness, simulated Seed recharges, and simulated DateLab checkout |
| `APP_MODE=pilot` | Legacy Google Identity (`accounts.google.com`) invite-only mode; enforced by [PilotReadiness.java](backend/src/main/java/com/unfold/PilotReadiness.java) to fail startup if password hashes exist in DB |
| `APP_MODE=production` | Disables demo accounts and simulated charges; [ProductionConfig.java](backend/src/main/java/com/unfold/ProductionConfig.java) **refuses startup** unless `APP_ORIGIN` is public HTTPS, `COOKIE_SECURE=true`, `ADMIN_EMAIL`/`SUPPORT_EMAIL` are non-test mailboxes, and STARTTLS SMTP (`SMTP_HOST`, `SMTP_USER`, `SMTP_PASSWORD`, `SMTP_AUTH=true`, `SMTP_TLS=true`, `SMTP_FROM`) is configured |
| `BUSINESS_DEMO=true` | Only effective when `APP_MODE=demo`; enables passwordless **Demo partner studio** (`partner`) and **Demo monetization desk** (`demo_admin`) on an isolated database |
| `PURCHASED_BOOKING_ENABLED` | Defaults to `false`; gates redeeming `purchased` Seed lots toward DateLab checkout until payment/regulatory review is complete |

### 1.4 Trust Boundaries & Role Matrix

Enforced by Spring Security ([SecurityConfig.java](backend/src/main/java/com/unfold/SecurityConfig.java)) and service-layer guards ([Connections.java](backend/src/main/java/com/unfold/Connections.java), [Operations.java](backend/src/main/java/com/unfold/Operations.java), [Auth.java](backend/src/main/java/com/unfold/Auth.java)):

| Role | Identification | Permitted Surface | Blocked Surface |
|---|---|---|---|
| **Anonymous** | No valid `unfold_session` JWT | `/api/health`, `/api/config`, `/api/csrf`, `/api/auth/**`, `/api/seeds/events` (HMAC-verified) | All authenticated APIs |
| **Verified Member** | `accounts.verified = true` + `consent_version = 'pilot-v1'` + adult Bengaluru profile, absent from `commercial_roles` | Matching, lists, chat, Seeds wallet, DateLab consumer flows, mutual planning | `/api/admin/**`, `/api/business/admin`, `/api/business/partner`, other users' private lists/chats/photos |
| **Safety Moderator** | `Auth.admin(id)`: verified account whose email matches `ADMIN_EMAIL` | Member flows + `/api/admin/**` + `/api/business/admin` commercial analytics/controls | Cannot suspend own moderator account |
| **Partner (`partner`)** | Row in `commercial_roles(role='partner')` mapped to `experience_providers.owner` | `/api/me`, `/api/business/partner`, `/api/business/listings/**`, `/api/business/redeem/**`, `/api/business/bookings/{id}/cancel`, `/api/planning/groups`, `/api/planning/requests/{id}/bid` | **Blocked at filter chain** from `/api/lists/**`, `/api/conversations/**`, `/api/profiles/**`, `/api/datelab/**`, `/api/admin/**` |
| **Commercial Admin (`demo_admin`)** | Row in `commercial_roles(role='demo_admin')` (demo only) | `/api/me`, `/api/business/admin`, `/api/business/commercial-metrics`, pricing/rules/approvals/campaigns | **Blocked at filter chain** from `/api/lists/**`, `/api/conversations/**`, `/api/profiles/**`, `/api/admin/**` |

---

## 2. Low-Level Design (LLD)

### 2.1 Authentication, Sessions, CSRF & Rate Limiting

- **Session Tokens ([Auth.java](backend/src/main/java/com/unfold/Auth.java), [SecurityConfig.java](backend/src/main/java/com/unfold/SecurityConfig.java))**:
  - `issue()` generates an HS256 JWT (`issuer="unfold"`, `sub=userId`, `jti=sessionUuid`, TTL `7200s` / 2 hours) signed with `JWT_SECRET` (minimum 44 characters enforced on startup) and inserts `(id, user_id, expires_at)` into `sessions`.
  - Stored in `unfold_session` cookie (`HttpOnly`, `SameSite=Lax`, `Path=/`, `Secure=${COOKIE_SECURE}`).
  - `JwtDecoder` validates **every request** against PostgreSQL (`sessions.expires_at > now() AND NOT accounts.suspended`), enabling immediate session revocation on logout, account suspension, password reset, or deletion.
- **CSRF Protection**: `CookieCsrfTokenRepository` (`HttpOnly`, `SameSite=Lax`) paired with `X-XSRF-TOKEN` fetched via `GET /api/csrf`. Only `POST /api/seeds/events` (HMAC-signed payment callback) is CSRF-exempt.
- **Abuse Rate Limiting ([AbuseLimits.java](backend/src/main/java/com/unfold/AbuseLimits.java))**: In-memory sliding 60-second `ConcurrentHashMap` filter (bounded at `10,000` entries):
  - `30 POST/min` per IP on `/api/auth/(login|register|google|recover|reset)`, `/api/seeds/challenge`, and `/api/seeds/verify`.
  - `6 POST/min` per IP on `/api/me/photo`.
- **Image Processing ([Safety.java](backend/src/main/java/com/unfold/Safety.java), [BusinessManagement.java](backend/src/main/java/com/unfold/BusinessManagement.java))**:
  - Member profile photos: JPEG/PNG `<= 2 MB` and `<= 20 MP`, scaled to max `1200px`, re-encoded as RGB JPEG (stripping EXIF metadata), stored in `photos.bytes`, served with `Cache-Control: no-store` only to self or unblocked eligible peers.
  - Experience listing images: JPEG/PNG `<= 6 MP`, re-encoded as PNG in `experiences.image`.
- **Real-Time Updates ([Live.java](backend/src/main/java/com/unfold/Live.java))**: Authenticated WebSocket at `/ws` restricted to `APP_ORIGIN`. `changed(long... ids)` registers a `TransactionSynchronization.afterCommit()` callback so connected peers only receive `{"type":"refresh"}` after PostgreSQL commit. Every 15 seconds `revalidate()` closes sockets with revoked or expired JWTs. Clients additionally poll open lists/chats every `4s` and list summaries every `10s`.

### 2.2 Discovery, Matching & Concurrency Guarantees

- **Mutual Discovery (`FIT` SQL predicate in [Lists.java](backend/src/main/java/com/unfold/Lists.java))**: Both accounts must share the same `demo_pool`, have `verified=true`, `consent_version IS NOT NULL`, `paused=false`, `suspended=false`, Bengaluru city, mutually satisfied `gender`/`interested_in` and `min_age`/`max_age`, zero rows in `blocks`, and zero rows in `conversations`. Unseen invitations sort first (`LEFT JOIN invitation_seen`).
- **One Open Invitation**: Enforced by PostgreSQL partial unique index `one_open_invitation ON list_invitations(author) WHERE status='open'`.
- **Deadlock-Free Acceptance ([Lists.java](backend/src/main/java/com/unfold/Lists.java#L82))**:
  1. `Connections.pair(u, other)` acquires `SELECT id FROM accounts WHERE id IN (?,?) ORDER BY id FOR UPDATE` in deterministic ascending ID order.
  2. Locks `list_invitations` and `list_replies` `FOR UPDATE`.
  3. Checks idempotency via `(reply, client_id, item, note)` before charging `20` Seeds (`shared_list`).
  4. Re-verifies `FIT` eligibility inside the transaction, creates one row in `conversations(low_id, high_id)` (`low_id < high_id`), creates `shared_lists`, inserts positions `1` and `2` into `list_entries`, marks the invitation `matched`, closes other pending replies, and activates eligible referrals.
  - Concurrent acceptances of two different replies serialize on the invitation row lock; the second receives `409 Conflict`.
- **Six-Item Alternating Turns**: `Lists.add()` checks `shared_lists` access, enforces `client_id` idempotency, ensures `last.author != u` and `last.position < 6`, and inserts `position + 1`.

### 2.3 Unfold Seeds Economy, Ledger & OneID

```mermaid
flowchart LR
    Acc["accounts (id)"] -->|"ON DELETE SET NULL"| Wal["wallets (id, owner)"]
    Wal --> LotP["seed_lots (kind='promotional', expires_at=+180d)"]
    Wal --> LotB["seed_lots (kind='purchased', expires_at=NULL)"]
    Wal --> LotV["seed_lots (kind='partner', funding_provider)"]
    LotP --> Ent["seed_entries (lot, delta, reason, reference)\nTRIGGER: immutable_entries"]
    LotB --> Ent
    LotV --> Ent
    Ent --> View["VIEW seed_balances (sum(delta) AS remaining)"]
```

- **Append-Only Ledger ([Seeds.java](backend/src/main/java/com/unfold/Seeds.java), [V7__seeds.sql](backend/src/main/resources/db/migration/V7__seeds.sql))**:
  - `seed_entries` has `CHECK (delta <> 0)`, `UNIQUE (lot, reference)`, and trigger `BEFORE UPDATE OR DELETE ... RAISE EXCEPTION 'financial entries are append-only'`.
  - `Seeds.wallet(user)` acquires `SELECT id FROM wallets WHERE owner=? FOR UPDATE`, serializing concurrent debits/credits for that user.
  - `Seeds.spend()` iterates unexpired `seed_balances` ordered by `expires_at NULLS LAST, id` (consuming expiring promotional credits first) and atomically rolls back if `left > 0`, throwing `409` with exact available vs. required Seeds.
  - **Double-Counting Prevention**: Promotional, purchased, and partner-funded lots remain strictly separated; `Operations.dashboard()` tracks `recharge_receipts_paise` separately from DateLab `gross_value_paise`, `commissions_paise`, and `contribution_paise`.
- **Feature Pricing (`feature_prices`)**: Charged endpoints require `acceptedSeeds` matching the current DB price; stale frontend prices return `409`:
  - `invitation` (`30`), `shared_list` (`20`), `conversation` (`50`, paid once by either peer; `FOR UPDATE` on `conversations` makes concurrent unlocks safe), `activity` (`20`, guarded by `INSERT INTO activities ... ON CONFLICT DO NOTHING`), `advanced_discovery` (`25`, guarded by `INSERT INTO discovery_access ... ON CONFLICT DO NOTHING`), `itinerary` (`20`, guarded by `date_itineraries` PK).
- **Simulated Recharge Flow ([SeedWallet.java](backend/src/main/java/com/unfold/SeedWallet.java), [CommerceProviders.java](backend/src/main/java/com/unfold/CommerceProviders.java))**:
  - `POST /api/seeds/orders` locks `recharge_packages` pricing server-side and is idempotent on `(wallet, request_id)`.
  - `PaymentProvider` computes/verifies `HMAC-SHA256("simulated-payment|" + orderId + "/" + paise + "/" + paid)` with `ONEID_SECRET` using constant-time `MessageDigest.isEqual`.
  - `settle()` locks `recharge_orders FOR UPDATE`, logs `payment_events(order_id, event_type)`, and transitions `pending` -> `paid` (or `failed`) once; replayed webhooks or transitions out of `failed`/`refunded` are no-ops.
  - `refund()` appends `-seeds` (`Recharge refund`) only if `order.status = 'paid'` and `seed_balances.remaining == order.seeds`.
- **OneID Duplicate-Account Prevention**:
  - Normalized email constraint: `UNIQUE INDEX normalized_email ON accounts(lower(trim(email)))`.
  - Verified phone constraint: `UNIQUE INDEX verified_phone ON oneid(phone_digest) WHERE verified`.
  - **Persistent Eligibility Registry**: `welcome_claims(email_digest PRIMARY KEY, phone_digest UNIQUE)` stores only `HMAC-SHA256` digests keyed by `ONEID_SECRET` and `claimed_at`. On `DELETE /api/me`, `wallets.owner` becomes `NULL` and `welcome_claims` persists—so re-registering with the same email or phone marks `oneid.eligible = false` and grants `0` welcome Seeds.
  - **OTP & Liveness**: `oneid` enforces 5-minute challenge expiry, 1-minute cooldown between requests, and max 5 verification attempts. `POST /api/seeds/mock-liveness` records consent timestamp (`mock_liveness_at`) without collecting photos, videos, biometric templates, or ID documents.
  - **Non-Accusatory Risk Signals**: `Auth.register()` stores day-keyed `HMAC("signup-day", date/ip/ua)` in `registration_signals` (purged after 24h) and logs a `risk_events` note if `> 4` signups share the signal within 1 hour—never treating shared IP/device alone as proof of duplicate identity.
  - **Referrals**: Self-referrals blocked by `CHECK(invitee <> inviter)`. Inviter receives `referral_policy.seeds` (default `15`, max `3` lifetime) only after the invitee passes OneID as an eligible first claim (`oneid.eligible = true`) and completes a mutual match (`Lists.accept`).

### 2.4 Connect Guard (Contact Information Protection)

Implemented in [ContactGuard.java](backend/src/main/java/com/unfold/ContactGuard.java):
1. Normalizes text with Unicode `NFKC`, lowercases (`Locale.ROOT`), and removes invisible formatting characters (`\p{Cf}`).
2. Strips permitted activity links first (`https://open.spotify.com/(track|album|playlist)/...` and `https://goodreads.com/book/show/...` with optional benign query strings) so track/book IDs are never flagged as phone numbers.
3. Rejects matches (`409` error preserving user input for editing) against:
   - Emails including obfuscated forms (`[at]`/`(at)`, `[dot]`/`(dot)`, spaced letters `m y n a m e @ ...`, and word forms `name at gmail dot com`).
   - Handles (`@username`, `instagram/snapchat/telegram/insta/whatsapp/ig/sc/tg` handles).
   - Social links (`instagram.com/`, `snapchat.com/`, `t.me/`, `wa.me/`, `whatsapp.com/`, `facebook.com/`, `fb.com/`, `x.com/`, `twitter.com/`, `tiktok.com/`, `linkedin.com/`, `threads.net/`, `discord.gg/`, `discord.com/`, `signal.me/`).
   - Phone numbers of 10–15 digits separated by spaces/punctuation or written in English digit words (`zero`–`nine`).
4. Applied to profile fields, invitations, list replies, list entries, reverse requests, question-card answers, and messages. Bypassed on list entries, answers, and messages once both peers opt into `contact_consents` (`count = 2`).

### 2.5 DateLab Booking State Machine & Profitability Engine

```mermaid
stateDiagram-v2
    [*] --> proposed: Proposer submits slot and Seeds (expires least deadline or +1d)
    proposed --> pending: Guest confirms, locks slot and checks STOCK (+15m TTL)
    proposed --> cancelled: Cancel before start
    proposed --> expired: Scheduled sweep after expires_at
    pending --> confirmed: Full or 2-party split pay(), rechecks quote and debits Seeds
    pending --> cancelled: Cancel or failed payment refunds booking_payments
    pending --> expired: Scheduled sweep refunds partial split payment
    confirmed --> completed: Partner redeems QR ticket after starts_at
    confirmed --> cancelled: Cancel before starts_at restores Seeds and refunds INR
```

- **Inventory Locking (`STOCK` expression in [DateLab.java](backend/src/main/java/com/unfold/DateLab.java#L26))**:

Available places equal slot capacity minus the number of bookings that occupy a place. Each `confirmed` or `completed` booking counts. A `pending` or `group_pending` booking counts only while `expires_at > now()`.

`confirm()` acquires `FOR UPDATE` on the `experience_slots` row and re-evaluates `STOCK` to serialize concurrent last-slot bookings across competing pairs (`[200, 409]`).

- **Profitability & Margin Cap (`DateLab.cap()` in [DateLab.java](backend/src/main/java/com/unfold/DateLab.java#L39-L42))**: All monetary values use integer **paise** (`1 Seed = ₹1 = 100 paise`). If `price < minimum` (default `30000` = ₹300), promotional cap is `0`. Otherwise:

$$\text{promoCap} = \max\!\left(0,\;\min\!\left(\text{limit},\;\text{promoBalance},\;\left\lfloor\frac{\text{price} \times \text{percent}}{10000}\right\rfloor,\;\left\lfloor\frac{\text{price} - \text{payout} - \text{fees} - \text{minContribution}}{100}\right\rfloor\right)\right)$$

  - *Example*: `price = ₹1,300` (`130000`), `payout = ₹1,100` (`110000`), `fees = ₹50` (`5000`), `minContribution = ₹50` (`5000`), `percent = 10%` → 10% cap is `130` Seeds, margin cap is `(130000 - 110000 - 5000 - 5000) / 100 = 100` Seeds → server permits at most **`100` Seeds** (`₹1,200` payable, `₹100` contribution before fees/costs).
- **Best-Value Offer Resolution (`DateLab.quote()`)**: Selects the lowest price in `[payout, baseSlotPrice)` among active **Group Unlock** offers (`>= threshold` pairs with 2 commits in open conversations), the proposer's **Reverse Booking** `provider_bids`, **Unfold Drops** (`drop_price` released at `release_at <= now()`), and **Unfold Exclusives**.
- **Scheduled Sweeps (`@EnableScheduling`)**:
  - `DateLab.expire()` (every `30s`): Locks expired `proposed`/`pending` bookings with `FOR UPDATE SKIP LOCKED` and executes `reverse(id, "expired")`.
  - `Live.revalidate()` (every `15s`): Closes WebSockets whose JWT/session is invalid.
  - `Moderation.purge()` (every `1h`): Enforces data-retention TTLs (`registration_signals` `1d`, unverified `oneid` `1d`, expired `recovery_tokens`/`sessions`, `risk_events`/`reports`/`events` `30d`, `audit` `90d`).

---

## 3. Database Architecture & Schema (`V1`–`V14`)

### 3.1 Entity-Relationship Overview

```mermaid
erDiagram
    accounts ||--o| profiles : "1:1 profile"
    accounts ||--o{ sessions : "revocation"
    accounts ||--o{ list_invitations : "author"
    list_invitations ||--o{ list_replies : "contributions"
    conversations ||--|| shared_lists : "1:1 match"
    shared_lists ||--o{ list_entries : "1..6 turns"
    conversations ||--o{ messages : "chat"
    conversations ||--o{ contact_consents : "mutual sharing"

    accounts ||--o| wallets : "ON DELETE SET NULL"
    wallets ||--o{ seed_lots : "promo / purchased / partner"
    seed_lots ||--o{ seed_entries : "append-only"
    wallets ||--o{ recharge_orders : "idempotent request_id"
    accounts ||--o| oneid : "OTP & liveness"

    experience_providers ||--o{ experiences : "20 Bengaluru listings"
    experiences ||--o{ experience_slots : "capacity & Drop pricing"
    conversations ||--o{ date_interest : "private picks"
    conversations ||--o{ date_bookings : "slot reservations"
    date_bookings ||--o{ booking_payments : "full / split"
    experience_providers ||--o| partner_reward_pools : "visit rewards"
    experiences ||--o{ ad_campaigns : "Sponsored"
    ad_campaigns ||--o{ ad_events : "impressions, clicks, attribution"
```

### 3.2 Flyway Migration Breakdown & Key Constraints

All migrations live in [backend/src/main/resources/db/migration/](backend/src/main/resources/db/migration/):

| Migration | Tables / Views / Constraints Added |
|---|---|
| **V1** `foundation` | `accounts`, `profiles` (`CHECK birth_date <= CURRENT_DATE - 18y`, gender/age checks), `decisions` |
| **V2** `pilot` | `sessions`, `invitations`, `settings`, `blocks` (`actor <> target`), `conversations` (`UNIQUE(low_id, high_id)`, `CHECK(low_id < high_id)`), `messages` (`UNIQUE(sender, client_id)`), `activities`, `answers`, `rounds`, `photos`, `reports` (`expires_at = +30d`), `audit`, `events` |
| **V3** `invitation_lists` | `accounts.(demo_pool, verified, paused)`, `verification`, `list_invitations` (partial unique `one_open_invitation`), `list_replies` (`UNIQUE(invitation, respondent)`), `shared_lists`, `list_entries` (`position 1..6`, `UNIQUE(list_id, client_id)`), `invitation_seen` |
| **V4** `more_themes` | Expands `list_invitations` theme check to `'music','food','quiet','books','movies','games'` |
| **V5** `usernames` | `profiles.username` (`^[a-z0-9_]{3,24}$`, `UNIQUE`) |
| **V6** `conversation_reads` | `conversation_reads(conversation_id, user_id, last_read_message_id)` |
| **V7** `seeds` | `wallets` (`ON DELETE SET NULL`), `seed_lots` (`promotional`, `purchased`, `partner`), `seed_entries` + `immutable_entries` trigger, `seed_balances` view, `welcome_claims`, `oneid` + `verified_phone` partial unique index, `feature_prices`, `recharge_packages`, `recharge_orders` (`UNIQUE(wallet, request_id)`), `conversations.unlocked` (existing grandfathered `true`, new `false`), `contact_consents`, `list_invitations.request_id` (`UNIQUE(author, request_id)`) |
| **V8** `datelab` | `experience_providers` (4 demo providers), `experiences` (20 Bengaluru listings), `experience_slots` (34 days of slots + weekly Drops), `date_interest`, `date_bookings` (partial unique `active_pair_slot`), `booking_payments`, `booking_reviews`, `discount_rules` |
| **V9** `operations` | `commercial_roles`, `ad_campaigns`, `ad_events`, `referral_codes`, `referrals` (`invitee <> inviter`), `referral_policy`, `group_offers`, `group_commitments`, `reverse_requests`, `provider_bids`, `verification_reviews`, `risk_events` |
| **V10** `planning` | `date_preferences`, `price_comparisons`, `recovery_tokens`, `partner_applications`, `sponsorship_requests`, `experiences.(image, image_type)`, `discount_rules.(promo_days, partner_allowance)`, `date_bookings.(promotional, partner_funded, purchased)` |
| **V11** `feature_access` | `feature_prices` (`advanced_discovery=25`, `itinerary=20`), `discovery_access`, `date_itineraries`, unique index `normalized_email`, `acquisition_sources` |
| **V12** `risk_and_preferences` | `registration_signals` (`signal_window` index), time/distance/activity/public constraints on `date_preferences` and `experiences.(public_venue, distance_km)` |
| **V13** `slot_releases` | `experience_slots.release_at` (weekly scheduled Drops), `oneid.mock_liveness_at`, `payment_events(order_id, event_type)` |
| **V14** `partner_funding` | `seed_lots.funding_provider`, `partner_reward_pools(provider, budget, per_visit, issued)`, `partner_rewards` |

---

## 4. REST API & WebSocket Specification

All mutations (except `POST /api/seeds/events`) require `X-XSRF-TOKEN` from `GET /api/csrf` and cookie auth (`unfold_session`).

### 4.1 Authentication, Account & Safety

| Method & Route | Auth / Guard | Request / Params | Behavior & Notes |
|---|---|---|---|
| `GET /api/health` | Public | — | Probes `SELECT 1` on PostgreSQL; returns `{"status":"ok"}` |
| `GET /api/config` | Public | — | Returns `businessDemo`, `mode`, `googleClientId`, `supportEmail`, `consentVersion` |
| `GET /api/csrf` | Public | — | Issues CSRF cookie & returns `{token, header}` |
| `POST /api/auth/register` | Public (non-pilot), `30/m` | `{email, password, birthDate, referral?, campaign?}` | Adult 18–100 check, logs `registration_signals`, queues verification email |
| `POST /api/auth/login` | Public (non-pilot), `30/m` | `{email, password}` | Verifies BCrypt hash & `!suspended`, issues 2h session cookie |
| `POST /api/auth/verify` | Public | `{token}` | Consumes 1h verification UUID, sets `accounts.verified = true` |
| `POST /api/auth/recover` / `/reset` | Public, `30/m` | `{email}` / `{token, password}` | 15m recovery email; `/reset` updates password & deletes all user `sessions` |
| `POST /api/auth/google` | Pilot only, `30/m` | `{credential}` | Verifies Google RS256 ID token + `invitations` table |
| `POST /api/auth/logout` | Optional | — | Deletes current `sessions` row & clears cookie |
| `POST /api/auth/demo/{name}` | Demo only | `Ananya` \| `Dev` | Creates/logs in isolated `demo_pool=true` account + 500 welcome Seeds |
| `POST /api/auth/demo/dates/{name}` | Demo only | `Ira` \| `Nikhil` \| `Fern` | Creates Ira (430), Nikhil (0), Fern (500) + Ira↔Nikhil match |
| `POST /api/auth/demo/business/{role}` | Demo + `BUSINESS_DEMO` | `partner` \| `demo_admin` | Creates/logs in `commercial_roles` session |
| `POST /api/demo/reset` | Demo member | — | Resets Ananya/Dev invitations, matches, blocks, reports (preserves normal users & wallets) |
| `GET /api/me`; `DELETE /api/me` | Authenticated | — | Reads own account/profile; `DELETE` detaches wallet & cascades profile/lists/chats |
| `POST /api/me/consent`; `PUT /api/me/profile` | Authenticated | Consent / Profile JSON | Consent (`pilot-v1`); profile runs `ContactGuard` & username uniqueness |
| `POST /api/me/photo`; `GET /api/photos/{id}` | Auth (`6/m` upload) | Multipart JPEG/PNG `<=2MB` | Strips metadata via JPEG re-encode; `GET` checks `Connections.pair` |
| `POST /api/profiles/{id}/block`, `/report`; `POST /api/invitations/{id}/report` | Member | `{reason, messageId?}` | Block closes conversation; report rate-limited `5/hr` |

### 4.2 Lists, Matching & Chat

| Method & Route | Auth / Guard | Params / Body | Behavior |
|---|---|---|---|
| `GET /api/lists/discover` | Eligible member | — | Up to 30 mutually eligible invitations (unseen first) |
| `GET /api/lists/search?q=` | Eligible member | `q` (`2..40` chars) | `@username` or name search across eligible unblocked Bengaluru pool |
| `POST /api/lists/advanced` | Eligible member | `?acceptedSeeds=25` | Atomic `25`-Seed unlock in `discovery_access` (idempotent on conflict) |
| `GET /api/lists/advanced` | Discovery unlocked | `minAge`, `maxAge`, `theme` | Filtered discovery feed |
| `GET /api/lists/mine`; `POST /api/lists/invitations` | Member / Eligible | `{theme, description, clientId, acceptedSeeds}` | Inbox + pending replies; `POST` charges `30` Seeds (`clientId` idempotent, `ContactGuard`) |
| `POST /api/lists/invitations/{id}/seen`, `/close`, `/reply` | Eligible member | `{item, note, clientId}` | Mark seen, close open invite, or send free private item 1 (`ContactGuard`) |
| `POST /api/lists/replies/{id}/withdraw`, `/pass`, `/accept` | Respondent / Author | `{item, note, clientId, acceptedSeeds}` | `accept` locks accounts/invite/reply, charges `20` Seeds, creates match & activates referrals |
| `GET /api/lists`, `/{id}`; `POST /api/lists/{id}/entries` | Participant | `{item, note, clientId}` | History with `unread_count`; alternating turns up to 6 items (`ContactGuard` unless sharing) |
| `POST /api/lists/pause` | Member | `{paused}` | Toggles discovery visibility without closing active chats |
| `POST /api/conversations/{id}/unlock` | Participant | `?acceptedSeeds=50` | Row-locked once-per-pair `50`-Seed chat unlock |
| `GET/POST /api/conversations/{id}/messages`; `POST .../read` | Participant | `{clientId, body}` / `?before=` | Paginated chat (`50`), `30 msg/min` cap, `ContactGuard` unless both consented |
| `POST /api/conversations/{id}/sharing`, `/unmatch` | Participant | `{enabled}` | Mutual contact-sharing consent; unmatch closes list & chat |
| `GET/POST /api/conversations/{id}/activity/*` | Participant | `propose (?acceptedSeeds=20)`, `accept`, `answer`, `skip` | 3-card reveal activity (`20` Seeds on first propose) |
| `WS /ws` | Authenticated member | Cookie JWT | Server push `{"type":"refresh"}` post-commit |

### 4.3 Seeds, OneID, DateLab & Mutual Planning

| Method & Route | Auth / Guard | Params / Body | Behavior |
|---|---|---|---|
| `GET /api/seeds` | Member | — | Balances by lot type, expiring lots, history, orders, packages, feature prices, referral code, `saved`, `consumed`, `livenessAt`, `reviewStatus` |
| `POST /api/seeds/challenge`, `/verify`, `/mock-liveness` | Demo member (`30/m` OTP) | `{phone}` / `{code}` / `{consent}` | Mock OTP (`5m` TTL), `oneid` verification + `500` welcome Seeds if `welcome_claims` unused |
| `POST /api/seeds/orders`, `/{id}/simulate`, `/{id}/refund`; `POST /api/seeds/events` | Member (Webhook public+HMAC) | `{requestId, pack}` / `{id, success, signature}` | Server-priced orders, HMAC verification, idempotent settlement, unused-pack refunds |
| `GET /api/datelab`, `/available?day=`, `/{id}/slots`, `/quote/{slot}` | Member | `?conversation=` | Published catalogue, IST availability, open slots, best-value quote + margin `cap()` |
| `POST /api/datelab/{exp}/interest/{conv}` | Participant | — | Records private pick; returns `{"mutual": boolean}` |
| `POST /api/datelab/proposals` | Demo Participant | `{conversation, slot, seeds, split, quotedPrice}` | Requires mutual pick, creates `proposed` booking (`active_pair_slot` unique) |
| `POST /api/datelab/bookings/{id}/confirm`, `/pay`, `/cancel`, `/itinerary`, `/review` | Participant | `?success=`, `?acceptedSeeds=20`, `?stars=1..5` | Guest confirms (`pending`), payer(s) pay (`confirmed`), cancel/expire reverses Seeds & INR, `itinerary` (`20` Seeds), `review` after `completed` |
| `GET /api/datelab/bookings` | Member | — | Booking history with QR `ticket` UUID while `confirmed` |
| `POST /api/planning/{conv}/preferences`; `GET .../recommendations` | Participant | Category, budget, area, day, hours, `travelKm`, `stepFree`, `publicOnly`, `activity` | Private preferences; reveals experiences satisfying **both** participants |
| `POST/GET /api/planning/requests`; `POST /api/planning/requests/{id}/bid` | Member / Partner | Requirements / `{slot, price, inclusions}` | Reverse Booking requests & competing partner bids |
| `GET/POST /api/planning/groups`; `POST /api/planning/groups/{id}/{conv}` | Auth / Partner / Participant | `{experience, threshold, price, deadline}` | Group Unlock creation & free pair commitments |

### 4.4 Partner Studio, Commercial Admin & Safety Moderation

| Method & Route | Role Guard | Purpose |
|---|---|---|
| `GET /api/business/role` | Authenticated | Returns `member`, `admin`, `partner`, or `demo_admin` |
| `GET /api/business/partner`; `POST .../listings`, `/listings/{id}/edit`, `/listings/{id}/image`, `/listings/{id}/slots`, `/listings/{id}/sponsor`, `/redeem/{ticket}`, `/bookings/{id}/cancel` | `partner` | Studio metrics, experience creation/edit (reverts `published=false`), PNG/JPEG upload, slot/Drop creation, sponsorship request, QR redemption (`+` partner visit reward if pool funded), provider cancellation |
| `GET /api/business/admin`, `/commercial-metrics`, `/applications` | `admin` / `demo_admin` | Full wallet, booking, margin, feature, campaign, referral, risk, and application metrics |
| `POST /api/business/prices/{f}`, `/packages/{n}`, `/rules`, `/publish/{id}`, `/applications/{owner}`, `/review/{owner}`, `/funding/{provider}`, `/listings/{id}/comparison`, `/referral-policy`, `/campaigns`, `/campaigns/{id}` | `admin` / `demo_admin` (except `/apply`, `/review` for members) | Live pricing/margin configuration, partner & listing approvals, verified price comparisons, partner reward pool funding, campaign creation/toggling |
| `POST /api/business/placement`, `/placement/{token}/{impression\|click}` | Member | Frequency-capped ad assignment & deduplicated event tracking |
| `GET /api/admin`; `POST /api/admin/pause`, `/invitations`, `/accounts/{id}/suspend`, `/reports/{id}/resolve`, `/reports/{id}/hide` | Verified `ADMIN_EMAIL` | Safety moderation dashboard, report resolution, invitation hiding, account suspension |

---

## 5. Frontend Architecture & Design System

- **Brand Tokens & Stylesheets**:
  - [unfold.css](frontend/src/unfold.css): Defines `--crimson: #8B0D1D`, `--rose: #E63946`, `--coral: #FF7F8A`, `--blush: #FFE3E6`, `--cream: #FFF9F7`, editorial `Newsreader` headings + `Plus Jakarta Sans` UI text, responsive desktop nav + mobile bottom/top bar (`Discover`, `My invitations`, `Our lists`, `DateLab`, `Profile`, plus header Seed balance pill).
  - [commerce.css](frontend/src/commerce.css): Styles Seed wallet, recharge grid, DateLab hero & filters, `.price-breakdown`, `.date-pass` perforated QR ticket card, `.sponsor-card`, `.kpi-grid`, `.biz-metrics-grid`, and `.biz-form-grid`.
- **Component Structure**:
  - [App.tsx](frontend/src/App.tsx): Auth/consent/onboarding shell, theme-filtered discovery & `@username` search, author inbox, shared 6-item list + chat view, insufficient-Seeds recovery prompt, and shared `Sponsored` placement.
  - [Logo.tsx](frontend/src/Logo.tsx): Reusable `<UnfoldMark/>` vector ribbon `U`-heart mark with unique per-instance SVG gradient IDs (`brand`, `light`, `mono`).
  - [Commerce.tsx](frontend/src/Commerce.tsx): `<Wallet/>` (OneID OTP/liveness, packages, simulated checkout, activity filters, expiration rules), `<Marketplace/>` (DateLab catalogue, mutual Date Match, Seed discount slider, split checkout, QR `<DatePass>`), and `<Sponsored/>` (`IntersectionObserver` 50%-visibility impression tracking).
  - [Business.tsx](frontend/src/Business.tsx): `<Business/>` (KPI strip, 3-column metrics, 2-column management grids for **Partner studio** & **Monetization desk**) and `<PlanningTools/>` (mutual private preferences, Name Your Date requests, Group Unlock).
  - [Conversation.tsx](frontend/src/Conversation.tsx): Legacy/reusable conversation view & `<SharedActivity/>` 3-round reveal panel.
  - [api.ts](frontend/src/api.ts): Fetch wrapper managing CSRF token caching, `401` expiry broadcast (`unfold-expired`), and WebSocket auto-reconnect (`4s`).
- **Nginx Cache Strategy ([frontend/nginx.conf](frontend/nginx.conf))**: Serves `/` and `index.html` with `Cache-Control: no-store, no-cache, must-revalidate` so browser reloads immediately see new builds, while hashed `/assets/*` bundles return `404` on stale paths and `Cache-Control: public, max-age=31536000, immutable`.

---

## 6. Configuration & Environment Variables

See [.env.example](.env.example). Generated local secrets live in `.env` (gitignored, created by `scripts/setup.sh`).

| Variable | Default (`compose.yaml` / `application.properties`) | Notes |
|---|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | `jdbc:postgresql://db:5432/unfold`, `unfold`, required | Managed SSL PostgreSQL in production (`?sslmode=require`) |
| `JWT_SECRET` | Required (`>= 44` chars) | Signs `unfold_session` HS256 JWTs; rotating invalidates sessions |
| `ONEID_SECRET` | Falls back to `JWT_SECRET` | Dedicated HMAC secret for `welcome_claims`, OTPs, and payment signatures |
| `APP_MODE` | `demo` | `demo` \| `pilot` \| `production` |
| `APP_ORIGIN`, `WEB_PORT`, `COOKIE_SECURE` | `http://localhost:5173`, `5173`, `false` | Production requires public `https://` origin and `COOKIE_SECURE=true` |
| `BUSINESS_DEMO` | `false` | Enables passwordless `partner` and `demo_admin` buttons in `demo` mode |
| `PURCHASED_BOOKING_ENABLED` | `false` | Feature flag gating `purchased` Seed redemption in DateLab checkout |
| `ADMIN_EMAIL`, `SUPPORT_EMAIL` | empty | `ADMIN_EMAIL` enables Moderation + Admin commercial views once email-verified |
| `SMTP_HOST`, `SMTP_PORT`, `SMTP_USER`, `SMTP_PASSWORD`, `SMTP_AUTH`, `SMTP_TLS`, `SMTP_FROM` | `mailpit` / `localhost`, `1025`, `false`, `hello@unfold.example` | Production requires authenticated STARTTLS SMTP (`587`) |

---

## 7. Local Setup & Demo Walkthroughs

```sh
sh scripts/setup.sh
BUSINESS_DEMO=true docker compose up --build -d
```

- **App**: http://localhost:5173 · **Mailpit Inbox**: http://localhost:8025 · **Stop without deleting data**: `docker compose down`
- Use two independent browser profiles (or normal + private window) for two-user flows:
  1. **Matching & Seeds**: **Try as Ananya** + **Try as Dev** → post invitation (`30` Seeds) → free first track → accept (`20` Seeds) → add track 3 → unlock chat (`50` Seeds) → unmatch.
  2. **DateLab & Split Checkout**: **DateLab demo accounts → Ira** (`430` Seeds) + **Nikhil** (`0` Seeds) → both select the same listing (**Like & check Date Match**) → Ira proposes slot with Seed slider & split payment → Nikhil confirms & both simulate payment → QR **Unfold Date Pass** generated.
  3. **Partner & Admin**: **Demo partner studio** (create listings, upload images, add Drops/Group offers, bid on reverse requests, redeem QR ticket after slot start) and **Demo monetization desk** (KPIs, margins, prices, approvals, campaigns).
  4. **Normal User + OneID**: **Make a beginning** → verify via Mailpit (`:8025`) → consent & profile → **Seed wallet** mock OTP → receive `500` welcome Seeds.

---

## 8. Verification & Automated Test Suite

| Suite | Command | What It Verifies |
|---|---|---|
| **Frontend Build** | `cd frontend && npm run build` | TypeScript compilation (`tsc -b`) + Vite production bundle |
| **Backend Unit Tests** | `cd backend && mvn -B test` | 9 JUnit tests across [ProductionConfigTest.java](backend/src/test/java/com/unfold/ProductionConfigTest.java) (3), [AuthTest.java](backend/src/test/java/com/unfold/AuthTest.java) (4), and [MonetizationTest.java](backend/src/test/java/com/unfold/MonetizationTest.java) (2 covering `DateLab.cap()` bounds and `ContactGuard` edge cases) |
| **PostgreSQL Ledger Check** | `docker compose exec -T db psql -U unfold -d unfold -v ON_ERROR_STOP=1 < tests/ledger.sql` | Expired lot exclusion (`remaining` unavailable after `expires_at`) and SQL trigger rejection of `UPDATE`/`DELETE` on `seed_entries` (rolled back cleanly) |
| **Playwright E2E Suite** | `docker compose down && docker compose -p unfold-seeds-test -f compose.yaml -f compose.test.yaml up --build -d mailpit db backend frontend && docker compose -p unfold-seeds-test -f compose.yaml -f compose.test.yaml run --build --rm --no-deps verify` | **26 end-to-end checks** across [journey.cjs](tests/journey.cjs), [commerce.cjs](tests/commerce.cjs), and [business.cjs](tests/business.cjs): 2-browser matching, unread persistence, Mailpit verification, adult/preference/pool isolation, concurrent acceptances, server-priced recharge, HMAC rejection/replay/failure/refund, mutual Date Match, last-slot race (`[200, 409]`), split-payment expiry & failure reversal, QR redemption + partner reward, Group Unlock + Reverse Booking, `ContactGuard` + mutual sharing, failed feature zero-charge, concurrent unlock/filter deduplication, referral activation, re-registration welcome-claim block, role isolation, mobile/desktop overflow checks, and zero JS errors. Outputs [results.json](docs/verification/results.json) & screenshots to `docs/verification/` |
| **Production Image** | `docker build -t unfold:local .` | Full multi-stage Node + Maven `verify` + Temurin JRE production build |

---

## 9. Deployment & Production Boundaries

### 9.1 Deployment Options
- **Production Blueprint ([deploy/render-production.yaml](deploy/render-production.yaml))**: Uses Render paid web-service plan (outbound SMTP `465`/`587` is blocked on Render free tier). Provide managed PostgreSQL (`DB_URL` with `?sslmode=require`), HTTPS `APP_ORIGIN`, `ADMIN_EMAIL`, `SUPPORT_EMAIL`, and authenticated STARTTLS SMTP.
- **Evaluator Demo Blueprint ([render.yaml](render.yaml))**: Free-tier isolated demo (`APP_MODE=demo`, `COOKIE_SECURE=true`). `BUSINESS_DEMO` defaults to `false`; enable only on an isolated demo DB.
- **Generic Container Hosts**: Build [Dockerfile](Dockerfile), expose `PORT` (`8080`) behind HTTPS, attach managed PostgreSQL with backups, and keep `JWT_SECRET` + `ONEID_SECRET` stable across restarts.

### 9.2 Implemented vs. Future Production Scope
- **Implemented Today**: Complete matching/list/chat system, OneID mock OTP/liveness, persistent duplicate welcome-claim prevention, immutable Seed ledger, configurable feature pricing & insufficient-Seeds UX, simulated recharges + HMAC webhooks + refunds, Connect Guard + mutual consent sharing, 20-experience Bengaluru DateLab catalogue, mutual preferences, Date Match, margin-capped Seed checkout, split payments, 15m slot locking & expiration sweep, QR Date Pass, Partner Studio, Monetization Desk, Group Unlock, Reverse Booking bids, referrals, and contextual `Sponsored` placements.
- **Future Production Integrations**: Live payment gateway adapter (e.g., Razorpay API + raw webhook verification), live SMS OTP & third-party selfie/liveness KYC, signed commercial partner contracts & automated payout disbursement, live competitor price-verification feeds, production ad-network contracts, push notifications, GPS distance calculation, and real-time typing indicators.

---

## 10. Source Map & Third-Party Components

- **Backend ([backend/src/main/java/com/unfold/](backend/src/main/java/com/unfold/))**: `UnfoldApplication`, `SecurityConfig`, `ProductionConfig`, `PilotReadiness`, `AbuseLimits`, `Errors`, `Auth`, `VerificationMail`, `Api`, `Connections`, `Lists`, `Chat`, `Live`, `Safety`, `Moderation`, `ContentModeration`, `Demo`, `Seeds`, `SeedWallet`, `CommerceProviders`, `ContactGuard`, `DateLab`, `Planning`, `Operations`, `BusinessManagement`, `CommerceDemo`.
- **Frontend ([frontend/src/](frontend/src/))**: `main.tsx`, `App.tsx`, `Logo.tsx`, `Commerce.tsx`, `Business.tsx`, `Conversation.tsx`, `ProfileEditor.tsx`, `Pilot.tsx`, `api.ts`, `themes.ts`, `unfold.css`, `commerce.css`, `styles.css`.
- **Infrastructure & Tests**: [compose.yaml](compose.yaml), [compose.test.yaml](compose.test.yaml), [Dockerfile](Dockerfile), [render.yaml](render.yaml), [deploy/render-production.yaml](deploy/render-production.yaml), [scripts/setup.sh](scripts/setup.sh), [docs/monetization.md](docs/monetization.md), [tests/journey.cjs](tests/journey.cjs), [tests/commerce.cjs](tests/commerce.cjs), [tests/business.cjs](tests/business.cjs), [tests/ledger.sql](tests/ledger.sql).
- **Third-Party Libraries**: React, TypeScript, Vite, Tailwind CSS, Lucide Icons, `qrcode.react`, Spring Boot/Security/JDBC/Mail/WebSocket, Nimbus JWT, BCrypt, Flyway, PostgreSQL 16, Nginx, Eclipse Temurin, Maven, Mailpit, Playwright, Chromium. Demo portraits and DateLab category imagery are illustrative Unsplash assets rather than real members or live commercial venues.
