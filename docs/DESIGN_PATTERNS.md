# DhandhaWala design patterns and LLD rules

Rule for every slice: extensible first. Pick the pattern that fits the
problem, keep the rule in one place, and leave a named extension point
instead of a copied branch. No pattern for its own sake - a small enum
that owns its rule beats a class hierarchy nobody needs yet.

## Patterns already in use

| Area | Pattern | Where | Extension point |
| --- | --- | --- | --- |
| Module layout | Layered architecture, feature modules | controller / service / domain / dto / entity / repository per feature (local refactor, pending push) | New feature = new module, same layers |
| Persistence | Repository | Spring Data JPA repositories in `persistence/` | New aggregate = entity + repository pair |
| Optional database | Adapter selection via `ObjectProvider` | Services fall back to in-memory maps when `DATABASE_URL` is unset | See gap 1 below |
| Orders | State (transition map on the enum) | `OrderStatus.canMoveTo` | New status or transition edited in one switch |
| Roles | RBAC policy map | `RolePermissions` EnumMap | New permission = enum value + map entry |
| Bills and orders | Snapshot | Lines copy product name and price at sale time | Price edits never rewrite history |
| Customers | Append-only ledger | `customer_due_entries` with balance-after per entry | Discount/write-off = new `DueEntryType` |
| Due changes | Strategy via enum polymorphism | `DueEntryType.applyTo` owns DUE vs PAYMENT balance rule | One `adjustDue` flow in `CustomerService` |
| Udhaar billing | Strategy flag on enum + compensating actions | `PaymentMethod.requiresCustomer` (UDHAAR only); `BillService` validates the customer before stock moves, posts a DUE entry (`Bill #N`) via `CustomerService` after saving the bill, and removes the bill + restores stock if posting fails | A future receivable method flips `requiresCustomer`; a future refund posts a PAYMENT entry the same way |
| Stock and payments | Atomic conditional update | `WHERE stock + delta >= 0`, `WHERE outstanding >= amount` | Same guard shape for any never-negative balance |
| Entities | Static factory | `Entity.from(domain)` / `toDomain()` | Mapping stays out of services |
| API input | DTO + Bean Validation | Request records per endpoint | Domain records stay persistence- and web-free |
| Errors | Centralised handler | `GlobalExceptionHandler` one JSON shape | New exception type maps in one place |
| OTP | Clock injection | `OtpService` takes a `Clock` | Deterministic expiry tests |
| Endpoint security | Declarative annotation + interceptor (Chain of Responsibility) | `@RequirePermission` per endpoint, `AuthInterceptor` checks token, tenant slug, RBAC | New endpoint = one annotation; new permission = enum + policy entry |
| Verified-email signup | Shared pending-signup hand-off | `PendingSignupService` for Google and email OTP | New login provider proves email, reuses shop-completion flow |
| Retried creates | Claim-first idempotency | `IdempotencyService.execute` with `(shop, operation, key)` unique constraint and SHA-256 payload fingerprint; adopters: order creation, bill creation, due payments | New endpoint = one `IdempotencyOperation` constant + one `execute(...)` call; replay returns the stored result, changed payload conflicts 409 |
| Smart listing copy | Strategy (provider) + fallback chain | `ListingSuggestionProvider` implementations ranked by priority; `LocalSmartListingProvider` is the deterministic always-on generator (category rules, pack-size extraction, copy templates), `SmartListingService` falls through to the next provider on failure | External AI provider = new implementation gated on its env keys in `isConfigured()`, higher priority; endpoint, RBAC and UI unchanged, and the response names the provider so the UI never claims an external model answered when the local one did |
| Dues reminder | Deep link, no server send | Customers page builds a `wa.me` link with normalized Indian number and prefilled polite message (shop name + outstanding amount) only when due > 0 and the phone is usable | A server-sent reminder channel later reuses the same message template behind a sender interface; the shopkeeper stays in control of sending today |

| Public storefront | Separate read model | `GET /api/shops/{slug}/storefront` returns photo, details, pack size, price, MRP offer and in-stock, never exact stock counts | Customer view never reuses the authenticated product DTO; the shop UPI id is shown on purpose as the payee address, like a counter QR |
| Store checkout | Same order aggregate, source-owned pricing | `POST /api/shops/{slug}/storefront/checkout` creates a PENDING order with payment method, address and note; `OrderSource.deliveryFeePaise` owns the delivery rule (dashboard free, storefront free above ₹499 else ₹25) | New channel = new `OrderSource` constant; per-shop delivery settings replace the constants later |
| Offer badge | Derived value | `Product.discountPercent()` computes from price and MRP, never stored | Badge can never disagree with prices |
| Udhaar checkout | Ledger on confirmation | Checkout resolves the khata customer by phone (`findOrCreateCustomer`); the DUE posts when the shop confirms, with stock, and a cancelled confirmed order reverses it with a PAYMENT entry | Same append-only khata as UDHAAR bills |
| Dashboard pages | Shared shell + typed API client | `dashboard/shell.tsx` owns login guard, nav, logout; `lib/api.ts` owns every endpoint and type; `dashboard/cart.tsx` shared by billing and orders | New module = one nav entry, one page, typed functions in `api.ts` |

## Rules for new slices

1. Money is paise in a `long`, formatted only at display. Never float.
2. Every shop-scoped uniqueness is composite `(shop_slug, x)`, enforced
   by a database constraint, with the service check only for a friendly
   error. The constraint is the real guard against races.
3. State machines live on the enum, not as if-chains in services.
4. Balances that must never go negative use a conditional UPDATE and
   check the affected-row count; never read-then-write.
5. History is append-only with snapshots; corrections are new entries.
6. Controllers stay thin: validate, delegate, map exceptions to status.
7. One commit per slice, tests for the rule that slice introduces.

## Known gaps, in priority order

1. **Dual-mode branching in services.** Each service branches between
   JPA and in-memory storage. The clean shape is a store port per module
   (interface) with JPA and in-memory adapters chosen once by Spring
   (Ports and Adapters). Deferred: it touches every module and needs a
   local JDK to refactor safely; do it module by module, customers or
   products first, once the structure refactor is pushed.
2. **Pending signup tokens are in memory.** They last 30 minutes on
   the single backend instance, which fits today. Before running
   multiple instances, move them behind a hashed-token table like
   sessions; callers do not change. (Shop endpoints themselves are
   authenticated and role-checked since 2026-12-30.)
3. **Balance and ledger are not one transaction.** The conditional
   balance UPDATE and the ledger INSERT are separate transactions, so a
   crash between them leaves a balance without its entry. Same shape in
   order confirm (stock, then order save). Fix with a unit-of-work /
   `TransactionTemplate` once the database is always on (gap 1 removes
   the in-memory branch that blocks `@Transactional` today).
4. **Idempotency crash window.** Orders, bills and due payments accept
   an `Idempotency-Key` header (claim-first, fingerprint conflict 409,
   replay 200). Claims abandoned by a crashed process are reclaimable
   after 2 minutes, so a crash between creating the resource and
   recording completion can still duplicate in that narrow window.
   Add-due entries do not accept a key yet.
5. **`PaymentMethod` behaviour is still thin.** UDHAAR posting landed
   2026-12-31 (`requiresCustomer` flag, DUE entry via
   `CustomerService`). UPI verification and refunds should extend the
   enum's behaviour (Strategy) the same way instead of branching in
   `BillService`.
6. **No `Money` value object.** Paise `long`s are correct but untyped;
   a small `Money` record would stop mixing price and quantity. Worth
   it when GST/tax calculation lands, invasive before that.
7. **`Instant.now()` in most services.** `OtpService` already injects a
   `Clock`; extend that when time-based rules (due reminders, expiry)
   need deterministic tests.
8. **No domain events.** Order confirmed, due added and low stock are
   natural events for WhatsApp messages and AI insights later. Add an
   event publisher (Observer) when the first consumer exists, not
   before.
9. **Ad-hoc filters.** Low-stock threshold and `onlyWithDues` are
   one-off queries; if reporting grows, move to Specification-style
   composable filters instead of multiplying repository methods.
