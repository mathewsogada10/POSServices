# Mogada POS Services

Java 21 / Spring Boot 3.5 / PostgreSQL transactional retail backend. The production application image serves **both this API and the sibling React app**, on one port and origin. PostgreSQL is a separate persistent service, not bundled inside the application image.

This is the first working implementation of [the requirements and market comparison](POS_Requirements_and_Market_Comparison.docx), not a claim that every roadmap item is complete. Native mobile source lives in `..\POSAndroid`; the web client lives in `..\POSWeb`. The three independent repositories are [POSServices](https://github.com/mathewsogada10/POSServices), [POSWeb](https://github.com/mathewsogada10/POSWeb), and [POSAndroid](https://github.com/mathewsogada10/POSAndroid).

## Start the entire web + backend system

Requirements: Docker Desktop with Linux containers, Docker Compose v2, internet for the first build. Keep the three folders as siblings:

```text
POS
  POSServices
  POSWeb
  POSAndroid
```

For a fresh checkout, clone into separate sibling folders from their shared parent:

```powershell
git clone https://github.com/mathewsogada10/POSServices.git
git clone https://github.com/mathewsogada10/POSWeb.git
git clone https://github.com/mathewsogada10/POSAndroid.git
```

From PowerShell:

```powershell
Set-Location Q:\src\mogada\POS\POSServices
$env:POS_DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Database password' -AsSecureString)).Password
$env:POS_ADMIN_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Initial owner password' -AsSecureString)).Password
docker compose up --build -d
docker compose logs -f app
```

Open **http://localhost:8080** after startup. Sign in as `admin` with the initial owner password. Passwords require at least 12 characters and at most 72 UTF-8 bytes. The bootstrap owner is only created when there are no users; changing this variable does not reset an existing password. Add individual team accounts from **Team access**.

The existing local store in this workspace is configured at **http://localhost:18081** to avoid the unrelated application on port 8080. For a new installation with a port conflict, set `$env:POS_PORT='18081'` before Compose startup. Container-internal port 8080 does not conflict with a different host port. Use a separate project and port 18082 for disposable end-to-end testing.

For training only, set `$env:POS_DEMO_DATA='true'` **before the first start**. An empty catalog receives 12 sample products with costed opening stock; no fake sales are inserted. Demo data remains in the database even after disabling this switch.

```powershell
Invoke-RestMethod http://localhost:8080/actuator/health
docker compose stop       # preserve database and containers
docker compose start
docker compose down       # remove containers; preserve database volume
```

Do not use `down -v` on a real store: that deletes its database volume. Keep the database password available to subsequent Compose commands. The `.env.example` contains placeholders only; an ignored `.env` is an alternative to shell variables. Replace all placeholder credentials if using it.

The app image is `mogada/pos:local`. To build without starting:

```powershell
docker build -t mogada/pos:local -f .\Dockerfile ..
```

The build context must be the parent containing `POSWeb` and `POSServices`. Node and Maven are build stages only; the final non-root JRE image contains the executable JAR and web assets. Compose binds the app to localhost, does not expose PostgreSQL to the host, drops app capabilities, and gives the app a read-only filesystem with temporary scratch space. Put HTTPS termination in front of it for non-local access; set `POS_SECURE_COOKIES=true` when browsers connect over HTTPS.

## First-store workflow

1. Configure currency, business timezone and store name before real transactions. The example defaults are illustrative, not confirmation of a tax jurisdiction.
2. Create products and barcode aliases in Inventory, or import a CSV through the web. Every variant is its own sellable SKU. Catalog creation does not create stock.
3. Optionally add suppliers and purchase orders. Receive stock with actual unit buying costs, supplier delivery reference and optional freight allocation.
4. Open a till with the physical opening cash float. Search/scan items, review server totals and collect payment.
5. Record only externally verified card/mobile payments with their unique references; this application does not charge a payment account itself.
6. Review receipts, approve stock counts, reconcile external tenders, and close the till with counted cash and a variance explanation where necessary.

## Implemented functionality

| Area | Behaviour |
| --- | --- |
| Catalog | SKU/name/internal UUID/barcode search; barcode aliases; category/unit; selling price, tax, reorder level; active/archive; optimistic edit versions; atomic import of up to 500 new products |
| Inventory | Immutable quantity/value ledger; actual-cost receiving; optional supplier/PO linkage; partial receipts; value-based freight allocation; no negative stock; damage/loss/internal-use write-offs |
| Stock taking | Physical count snapshot; version check at capture and approval; manager approval; ADMIN-only own-count override; stale counts never overwrite intervening activity |
| Purchasing | Suppliers; draft purchase orders; order/cancel transitions; partial/full receipt tracking; ordered quantity limits |
| Checkout | Server quotes; up to 100 lines; fractional quantities to 3 decimals; manager-authorized line discounts/reason; server price-change guard; atomic stock/tender/receipt posting |
| Payments | Cash, externally confirmed card/mobile money, split tenders, cash-only change; unique external references; manual evidence-backed reconciliation |
| Sales corrections | Immutable receipts; partial returns; original-cost reversal; cumulative quantity and original-tender limits; sellable restock or damaged write-off; exchange via return + separate new sale |
| Till control | Physical registers; one open till per operator/register; opening float; paid-in/out/safe-drop; cash availability; counted closure; variance/reason; manager operation/closure of other tills |
| Reporting | Inclusive daily/weekly/monthly/custom ranges; net sales/tax/COGS/gross profit; per-product profit; daily series; tender totals; stock loss; as-of inventory valuation; CSV export; maximum 366 days |
| Accountability | Individual roles; hashed expiring sessions; browser CSRF protection; native bearer auth; password change/revocation; account enable/disable; paginated audit trail |

### Bounded lookups and report trends

`GET /api/products` returns a page (default 25, maximum 100); the web checkout requests 12 and Android requests 30. `GET /api/products/lookup?code=...` resolves an active exact barcode, case-insensitive SKU or UUID without depending on fuzzy search pages, redacts cashier costs, and rejects ambiguous cross-product identifiers. Search wildcards are escaped literally.

`GET /api/purchasing/suppliers?q=...&page=0&size=25` now returns `PageResult<SupplierView>`, **not an unbounded array**. The limit is 100; the web table uses 25 and shared order/receiving pickers use 10. Name/contact search uses trigram indexes and deterministic name/ID ordering. Update any independent API consumer that used the old array response.

`GET /api/reports/trends?from=2028-01-29&to=2028-03-02&interval=WEEK` returns `{from,to,netSales,cogs,grossProfit,tax}` buckets. `interval` is `WEEK` (default, Monday-Sunday) or `MONTH` (calendar months). The configured business timezone determines dates; first/last buckets are clipped to the selected inclusive range. Empty buckets are zero-filled, returns subtract original values on their occurrence dates, and decimal aggregation reconciles with the range summary. Daily series now also include `tax`. Web and Android graph all four measures and expose exact period data; amounts may be negative for net-return periods.

## Financial rules

Buying cost is required for every stock receipt; zero is allowed for genuinely free stock, never silently assumed. Quantities use 3 decimals, cost/value 6 decimals, and payable money 2 decimals. Server arithmetic uses `BigDecimal`, tax-exclusive selling prices and HALF_UP line rounding. Browser arithmetic is display/input convenience only.

**Moving weighted average:** receiving 10 units at 100 and 10 at 140 creates 20 units valued at 2,400 (average 120). Selling 6 units at 180 with a 60 line discount has net revenue 1,020, historical COGS 720 and gross profit 300 before tax. A later receipt at 200 does not change that sale's cost. Selling the final remaining quantity consumes any residual stock value exactly.

Returns allocate the original line's net revenue, tax and cost cumulatively; the last partial return reverses the rounding remainder exactly. A sellable return restores its original cost, not today's average; a damaged return recognizes that value as a stock loss. Returns affect the period they occur in rather than rewriting the original reporting day. Stock losses are shown separately from sales COGS. **Gross profit is not net profit:** wages, rent, fees and other operating expenses are not deducted. Null margins indicate net revenue is non-positive.

Reports use the configured business timezone, inclusive start/end dates and an exclusive next-day upper bound. Sale, line, tender and stock-ledger timestamps share one occurrence instant. Historical reports use immutable transaction costs, not mutable current product prices. Read-only report operations use repeatable-read isolation.

## Package organization

Root package: `com.mogada.pos`. Feature modules have `controller`, `dto`, `model`, `repository`, and `service` packages as applicable.

```text
auth          accounts, roles, session login, password policy, security filters
catalog       sellable SKUs, aliases, prices, import
inventory     stock ledger, receiving, write-offs, stock counts
purchasing    suppliers, orders, receipt progression
till          registers, till sessions, cash movements
sales         quotes, checkout, immutable receipts, returns, tenders
reporting     PostgreSQL reporting queries and exports
audit         append-only application audit events
common        DTO paging, exceptions, amounts, base entity, command deduplication
config        security, environment properties, bootstrap, SPA routing
```

Controllers validate and authorize; services own business rules; repositories own persistence. DTO records, not JPA entities, define business APIs. Shared pricing, return allocation, stock posting, amount rules and command handling are reused. Flyway owns schema creation (`src\main\resources\db\migration`); Hibernate validates it and never recreates it. Add a new migration for any deployed schema change; do not edit an applied migration.

Product rows use deterministic pessimistic lock ordering; checkout locks its till first, then products. Database constraints provide final uniqueness/quantity safeguards. Network/provider calls are not made while inventory transactions are locked.

## API contract and safe recovery

Sign in on the web, then access `/swagger-ui/index.html` or `/v3/api-docs` as ADMIN/MANAGER. Main endpoint groups: `/api/auth`, `/api/products`, `/api/inventory`, `/api/purchasing`, `/api/tills`, `/api/sales`, `/api/reports`, `/api/settings`. DTOs and generated OpenAPI are the source of truth.

Browser login returns an HTTP-only SameSite Strict `POS_SESSION` cookie, never a JS-readable session token. Obtain `/api/auth/csrf` and submit its `token` as `X-XSRF-TOKEN` for writes. Android login submits `android:true` plus `X-POS-Client: android`, receives a bearer token, and sends `Authorization: Bearer ...` afterward. Sessions are stored hashed in the database, checked for active users/expiry on every request, and revoked on logout/password change/disable. Never log passwords, tokens or payment credentials.

Stock, sale, return, till, purchase-order, catalog/import, supplier/register setup, user-state and reconciliation commands require an **Idempotency-Key** (8-100 safe characters; use a random UUID). Same actor/operation/key/body returns the original response; changed content with the same key returns 409. PostgreSQL advisory transaction locks serialize duplicate requests. A command record, stock movements and financial records commit together. Responses are retained for recovery; do not purge command results without a retention/recovery design.

For a network timeout or 5xx, the client retains the original request/key and locks new financial actions until it is retried unchanged. **Do not collect payment again or invent another key.** A lost response is not proof of failure. Web commands survive refresh; native commands are encrypted and survive process death. Account creation/password operations do not persist password bodies; if account creation has an unknown outcome, check Team access before creating again.

Errors use `{ code, message, fields }` for validation/business/security failures (400/401/403/404/409/429). Unexpected server failures should be diagnosed from server logs; clients preserve uncertain commands instead of treating them as successful.

## Roles

| Role | Main capabilities |
| --- | --- |
| ADMIN | All operations, users, own-count approval override |
| MANAGER | Catalog, inventory, purchasing, discounts, returns, all tills, reports/reconciliation |
| CASHIER | Own till/checkout/receipts; catalog lookup without cost/profit disclosure |
| INVENTORY | Catalog lookup with buying values, suppliers/orders, receiving and count capture; no sales or profit reports |
| AUDITOR | Read-only sales/till history, financial reports and audit; no operational mutations |

All roles can manage their own password. Deactivation revokes sessions immediately; managers can close a disabled operator's open till from till history. Close tills before disabling accounts operationally. Backend authorization, not hidden navigation, enforces permissions.

**Forgotten passwords:** an ADMIN can reset **another active account** from web Team access after re-entering their own password. `POST /api/auth/users/{id}/password-reset` accepts `{currentPassword}` and returns `{username,temporaryPassword,expiresAt}` once with `Cache-Control: no-store`. The random temporary password expires after **24 hours**, is stored only as a BCrypt hash, and is never placed in audit details or command-result storage. Reset/disable/change/login operations serialize on the target user row; resetting revokes existing sessions. Reissuing a reset invalidates the previous password, including after an uncertain/lost response. Requests are throttled, not automatically retried, and deliberately excluded from idempotency-response persistence.

Login and `/api/auth/me` expose `passwordChangeRequired`. Temporary-password sessions can access only auth identity/CSRF/logout/password-change operations, not business APIs or API documentation; both cookie and bearer clients are subject to this gate. Their lifetime cannot exceed temporary-password expiry. Setting a different new password clears the restriction/expiry, revokes all sessions again, and requires a fresh login. Pending financial commands/open tills are retained. The web and native Android both implement this forced-change flow.

Self-reset through the administrator action is blocked; use the known-current-password change endpoint or another ADMIN. Disabled accounts must be enabled first. There is no email/SMS or sole-owner break-glass endpoint yet: keep another authorized administrator. `POS_ADMIN_PASSWORD` is bootstrap-only and never overwrites an existing password. Do not delete the database to regain access.

## Settings

| Variable | Default / purpose |
| --- | --- |
| `POS_DB_URL` | `jdbc:postgresql://localhost:5432/pos`; Compose supplies `db` host |
| `POS_DB_USER` | `pos` |
| `POS_DB_PASSWORD` | Required; also initializes PostgreSQL via Compose |
| `POS_ADMIN_USERNAME` | `admin`; first bootstrap only |
| `POS_ADMIN_PASSWORD` | Required for first empty-database bootstrap; Compose requires it to be set |
| `POS_STORE_NAME` | `Mogada Retail`; snapshotted on receipts |
| `POS_CURRENCY` | `KES`; a valid ISO currency code |
| `POS_TIME_ZONE` | `Africa/Nairobi`; a valid IANA timezone |
| `POS_SESSION_HOURS` | `8`; 1-24 hours |
| `POS_DEMO_DATA` | `false`; optional empty-catalog training seed |
| `POS_SECURE_COOKIES` | `false` for localhost HTTP; enable behind HTTPS |
| `POS_PORT` | `8080`; Compose host port, bound to localhost |

Settings are read-only in the UI and changed through server configuration/restart. Do not change the currency of an existing store with stock/sales without a deliberate migration; this is not foreign-exchange conversion. Changing timezone changes reporting day boundaries. Editing a product tax/price affects future sales, never historical snapshots. Changing `POS_DB_PASSWORD` does not rotate a password in an already initialized PostgreSQL volume; rotate the database role deliberately and update application configuration together.

## Local development and validation

Install JDK 21, use the included Maven wrapper, and run PostgreSQL 17 with the configured database. The database user must be able to create the `pg_trgm` extension used for indexed catalog search (or have an administrator provision it).

```powershell
.\mvnw.cmd spring-boot:run
.\mvnw.cmd spotless:check test
```

Tests require a working Docker engine and start isolated real PostgreSQL containers using Testcontainers, not H2. Coverage includes cost snapshots, fractional returns, duplicate/mismatched requests, concurrent last-unit checkout, stale counts, cash change/variance, requoting, validation/access, cookie/native sessions, business-date boundaries, formula-safe CSV, UUID/barcode search, return quotes, atomic import rollback and multibyte-password limits.

If Maven is not installed and Docker socket access is available, the project can be tested using the Maven image; Windows PowerShell example:

```powershell
docker run --rm --mount "type=bind,source=${PWD},target=/workspace" --mount "type=bind,source=/var/run/docker.sock,target=/var/run/docker.sock" -e TESTCONTAINERS_HOST_OVERRIDE=host.docker.internal -w /workspace maven:3.9.11-eclipse-temurin-21 mvn -B spotless:check test
```

The Linux socket path is inside Docker Desktop. Use a Maven cache volume for repeated builds if desired. See `..\POSWeb\README.md` for real Chromium end-to-end testing against the combined image and `..\POSAndroid\README.md` for APK builds.

## Backup and restore

Back up the **PostgreSQL database**, not the application container. Use an encrypted off-machine backup destination with access controls and test restoration regularly. PowerShell-safe binary backup (avoids piping binary dumps through old PowerShell):

```powershell
New-Item -ItemType Directory -Force .\backups | Out-Null
docker compose exec -T db pg_dump -U pos -d pos -Fc -f /tmp/pos.dump
docker compose cp db:/tmp/pos.dump .\backups\pos.dump
```

Restore into a controlled environment with the app stopped. The following **replaces matching database objects** from the backup; confirm the target first:

```powershell
docker compose stop app
docker compose cp .\backups\pos.dump db:/tmp/pos.dump
docker compose exec -T db pg_restore -U pos -d pos --clean --if-exists --no-owner /tmp/pos.dump
docker compose start app
```

Retain an untouched source backup, check command exit codes, verify Flyway startup/health, balances, receipts and reports before reopening tills. Copying ciphertext from Android to another device does not migrate its Android Keystore keys; server backups are authoritative.

## Deliberately not implemented yet

Offline selling/synchronization; integrated payment gateways/webhooks; certified fiscal/e-invoicing; multi-store/transfers; lot/expiry/serial tracking; weighed-scale/printer/cash-drawer integrations; customer credit/loyalty; expense ledger/full accounting; automated bank settlement; notification/outbox delivery; one-step exchange. Payment providers, country-specific tax rules, receipt requirements and hardware must be selected and integrated before treating the system as a jurisdiction-certified production POS. No card PAN/CVV is collected.
