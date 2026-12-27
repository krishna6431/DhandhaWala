# DhandhaWala free infrastructure

Goal: run the whole stack for ₹0 while building and demoing. Free tiers
sleep or cap usage, so this is for development and demos, not paying
customers yet.

## Stack

| Piece | Service | Free limits / catch |
| --- | --- | --- |
| Frontend (Next.js) | Vercel Hobby | 100 GB transfer/month. Personal, non-commercial use only |
| Backend (Spring Boot) | Render free web service | 750 hrs/month, sleeps after ~15 min idle, ~1 min wake |
| PostgreSQL | Neon free | ~1 GB/project, scales to zero, no card, does not expire |
| Redis (later) | Upstash free | 250 MB, 500K commands/month |
| CI | GitHub Actions | Free for public repos |
| Local dev | Docker Compose | Postgres + Redis on your machine |

Avoid Render free Postgres: it expires after about 30 days. Keep data on Neon.

## Setup order

1. **Neon** - create a project, copy host, database, user, password.
   JDBC URL format:
   `jdbc:postgresql://<host>/<database>?sslmode=require`
2. **Render** - New > Blueprint, connect this repo. `render.yaml` creates
   the backend service. Set `DATABASE_URL`, `DATABASE_USERNAME`,
   `DATABASE_PASSWORD` from Neon. Health check: `/api/health`.
3. **Vercel** - import this repo, set root directory to `frontend`, set
   `NEXT_PUBLIC_API_BASE_URL` to the Render URL.
4. Push to `main`: GitHub Actions runs backend tests and frontend build;
   Render and Vercel auto-deploy.

## When to pay

First paid step when real shops arrive: Render paid instance (no sleep)
or a small VPS, Vercel Pro for commercial use, Neon paid for more compute.
Until then, cold starts are the price of free.
