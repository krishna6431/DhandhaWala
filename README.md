# DhandhaWala

SaaS software for small shopkeepers and Instagram sellers.

DhandhaWala helps a small business run the whole shop from one place: products and inventory, POS billing with cash, UPI and udhaar/khata, orders from walk-in customers, Instagram and WhatsApp, customer dues, staff roles, and a shareable storefront catalog link for online sellers.

Smart listing copy generation is live in Inventory: type a product name and get an editable description, category, pack size, tags and offer text. It runs on a deterministic local generator today (no external AI model is called and no keys are needed), behind a provider strategy an external AI provider can plug into later. Photo-to-product listings, receipt scanning, reorder predictions and customer reply drafts stay on the roadmap - see `docs/ROADMAP.md`.

## Live demo

- Frontend (Vercel): https://dhandhawala.vercel.app/
- Backend (Render): https://dhandhawala-backend.onrender.com
- Health check: https://dhandhawala-backend.onrender.com/api/health
- Dashboard modules: inventory (`/dashboard/products`), billing (`/dashboard/billing`), orders (`/dashboard/orders`), customers and udhaar (`/dashboard/customers`), staff (`/dashboard/staff`)
- Customers page: one-tap WhatsApp dues reminder per customer with a balance (opens WhatsApp with a prefilled polite message; nothing is sent server-side)
- Bill creation and due payments accept an `Idempotency-Key` header like orders, so retries replay instead of double-applying stock or khata changes
- Public store page per shop: `https://dhandhawala.vercel.app/shop/{slug}` - Blinkit-style catalog with photos, MRP offers, search, categories, cart and checkout (UPI link, cash on delivery, udhaar khata), no login. Demo: https://dhandhawala.vercel.app/shop/demo-kirana-store

The backend sleeps when idle on the current hosting tier, so the first request can take about a minute to wake it.

## Stack

- Backend: Java 25, Spring Boot 4.2.1, PostgreSQL (Neon), Docker
- Login: email + password, Continue with Google (OAuth 2.0), email OTP
- Persistence and each login method switch on when their environment
  variables are set in Render - see `docs/AUTH_AND_DATABASE.md`
- Frontend: Next.js 16.5.2, React 19.2, TypeScript
- Daily habit: one small, meaningful commit every day

## Repository layout

- `backend/` - Spring Boot API
- `frontend/` - Next.js web app
- `docs/ROADMAP.md` - phased build plan
- `docker-compose.yml` - local PostgreSQL and Redis

## Run locally

Start the database and cache:

```bash
docker compose up -d
```

Start the backend:

```bash
cd backend
mvn spring-boot:run
```

Start the frontend:

```bash
cd frontend
npm install
npm run dev
```

## Commit style

Commit messages start with a plain verb and have no type prefix or colon.

Examples:

- Create DhandhaWala monorepo scaffold
- Added product inventory API
- Create shop onboarding flow
