# Login methods and database - setup guide

DhandhaWala supports three login methods, all ending in the same session:

1. **Email + password** - always on.
2. **Continue with Google** (OAuth 2.0 authorization-code flow) - on when
   `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` exist in Render.
3. **Email OTP** - a real 6-digit code emailed over SMTP, on when
   `SMTP_HOST`, `SMTP_USERNAME`, `SMTP_PASSWORD` and `MAIL_FROM` exist
   in Render. It works for login and for signup: a new email verifies
   the code, then creates its shop, same as a new Google user.
   Verifying a code also marks the email as verified.

## Who can call what

- Public on purpose: health, login methods, shop creation, and the
  public shop profile (name/city/slug only).
- Everything inside a shop (products, bills, orders, customers)
  needs the session token. The backend checks three things in one
  interceptor: token valid, token's shop matches the slug in the
  path, and the role holds the endpoint's permission
  (`@RequirePermission` on the endpoint, policy in `RolePermissions`).
  Staff bill and fulfil orders; managers also run products,
  customers/udhaar and reports; only the owner manages staff.
- Public registration only creates the first (owner) account of a new
  shop. After that the owner adds staff logins from their own token,
  so knowing a shop slug cannot hijack it.
- Logout revokes the token on the server, not just in the browser.

Data (shops, users, sessions, products, bills, OTP codes) persists to
**Neon PostgreSQL** when `DATABASE_URL` exists in Render. Before that,
the backend runs in memory and data resets on restart - nothing breaks,
features just report themselves off at `GET /api/auth/config`.

**Secrets rule:** type every value only into the Render / Neon / Google
dashboards yourself. Never paste them in chat, never commit them.

## 1. Database (Neon) - do this first

1. Open the existing Neon project `dhandhawala`, branch `production`.
2. Copy the connection string Neon shows (it looks like
   `postgres://user:password@host/neondb?sslmode=require`).
3. Render dashboard -> service `dhandhawala-backend` -> Environment:
   - `DATABASE_URL` = that connection string, pasted exactly as shown.
   - `DATABASE_USERNAME` / `DATABASE_PASSWORD` = leave empty (they are
     only needed if you use a `jdbc:` URL without credentials inside).
4. Save. Render redeploys; tables are created automatically on first boot.
5. Verify: `GET https://dhandhawala-backend.onrender.com/api/auth/config`
   shows `"databasePersistence": true`. Then create a shop, restart is
   no longer needed - log in again later and the shop is still there.

Note: shops/accounts created before the database was connected lived in
memory and will not migrate. Create your real shop after this step.

## 2. Google login

1. Google Cloud Console -> APIs & Services -> OAuth consent screen:
   External, app name `DhandhaWala`, your email as support/developer.
2. Credentials -> Create credentials -> OAuth client ID -> Web application.
3. Authorized JavaScript origin: `https://dhandhawala.vercel.app`
4. Authorized redirect URI (exact):
   `https://dhandhawala-backend.onrender.com/api/auth/oauth/google/callback`
5. Render -> Environment: `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET`
   from that client. `APP_BASE_URL` and `FRONTEND_URL` already have the
   right defaults in `render.yaml`.
6. Save, wait for redeploy, open https://dhandhawala.vercel.app/login -
   "Continue with Google" appears. New Google users land on onboarding
   to create their shop; existing users go straight to the dashboard.
   A Google email matching a password account links to that account.

## 3. Email OTP

Any SMTP account works. With Gmail:

1. Google Account -> Security -> 2-Step Verification -> App passwords:
   create one for "DhandhaWala" (this is not your account password).
2. Render -> Environment:
   - `SMTP_HOST` = `smtp.gmail.com`
   - `SMTP_PORT` = `587`
   - `SMTP_USERNAME` = your Gmail address
   - `SMTP_PASSWORD` = the App Password from step 1
   - `MAIL_FROM` = your Gmail address
3. Save, wait for redeploy. The login page gains an "Email code" tab.
   Codes expire in 10 minutes, allow 5 attempts, one per minute, and
   only a hash of each code is stored.

## Exact Render keys still needed for Google + OTP

As of 2026-12-30 the live backend reports
`{"passwordLogin":true,"googleLogin":false,"emailOtpLogin":false,"databasePersistence":true}`,
so database and password login are on; these keys are the missing
piece, entered by Krishna in Render -> `dhandhawala-backend` ->
Environment (never in chat or git):

- `GOOGLE_CLIENT_ID` = OAuth client id from Google Cloud Console
  (ends with `.apps.googleusercontent.com`)
- `GOOGLE_CLIENT_SECRET` = that client's secret
- `SMTP_HOST` = `smtp.gmail.com`
- `SMTP_PORT` = `587`
- `SMTP_USERNAME` = the Gmail address sending the codes
- `SMTP_PASSWORD` = a Gmail App Password for DhandhaWala (not the
  account password)
- `MAIL_FROM` = the same Gmail address

Already correct, do not change: `APP_BASE_URL` =
`https://dhandhawala-backend.onrender.com`, `FRONTEND_URL` =
`https://dhandhawala.vercel.app`, and the `DATABASE_*` set.
Google Cloud must also have origin `https://dhandhawala.vercel.app`
and redirect URI
`https://dhandhawala-backend.onrender.com/api/auth/oauth/google/callback`.
After saving, Render redeploys and `/api/auth/config` should flip
`googleLogin` and `emailOtpLogin` to `true`; the login page then
shows both options automatically.

## Interview notes

- One session concept: password, Google and OTP all issue the same
  opaque token; only its SHA-256 hash is stored in the `sessions` table.
- OAuth uses the authorization-code flow with a server-side code
  exchange and anti-CSRF `state`; the client secret never reaches the
  browser, and the session token returns in a URL fragment.
- Authorisation is declarative: `@RequirePermission` on each shop
  endpoint plus one interceptor doing authentication, tenant
  isolation (token shop = path slug) and the RBAC policy map, so a
  new endpoint is protected by one annotation, not copied checks.
- Google and email OTP share one pending-signup service: proving an
  email and creating the shop are separate steps, joined by a
  single-use 30-minute token.
- Persistence is conditional: `DatabaseConfig` builds the JPA beans only
  when `DATABASE_URL` exists, services fall back to in-memory maps, so
  the app never crash-loops waiting for a secret.
- Stock updates are a conditional `UPDATE ... WHERE stock + delta >= 0`,
  so concurrent sales cannot drive stock negative.
