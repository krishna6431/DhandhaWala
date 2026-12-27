"use client";

import Link from "next/link";
import { FormEvent, useState } from "react";
import { useRouter } from "next/navigation";
import { ApiError, login } from "../lib/api";

export default function LoginPage() {
  const router = useRouter();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function handleSubmit(event: FormEvent) {
    event.preventDefault();
    setError("");
    setBusy(true);
    try {
      await login(email.trim(), password);
      router.push("/dashboard");
    } catch (err) {
      setError(
        err instanceof ApiError && err.status === 401
          ? "Wrong email or password. If you have not created a shop yet, set one up first."
          : err instanceof Error
            ? err.message
            : "Login failed. Try again.",
      );
      setBusy(false);
    }
  }

  return (
    <main>
      <header className="topnav glass">
        <Link className="brand" href="/">
          <span className="brand-mark" aria-hidden="true">
            D
          </span>
          DhandhaWala
        </Link>
        <nav className="topnav-links" aria-label="Main">
          <Link className="topnav-cta" href="/onboarding">
            Create your shop
          </Link>
        </nav>
      </header>

      <div className="onboarding-layout">
        <section className="onboarding-intro">
          <p className="eyebrow">Welcome back</p>
          <h1>
            Your dukaan is <span className="gradient-text">waiting.</span>
          </h1>
          <p className="subtext">
            Log in to see sales, stock, orders, and udhaar for your shop.
          </p>
        </section>

        <form className="onboarding-form glass" onSubmit={handleSubmit}>
          <label>
            Email
            <input
              type="email"
              value={email}
              onChange={(event) => setEmail(event.target.value)}
              placeholder="you@example.com"
              autoComplete="email"
              required
            />
          </label>
          <label>
            Password
            <input
              type="password"
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              placeholder="Your password"
              autoComplete="current-password"
              required
            />
          </label>
          {error ? (
            <p className="form-error" role="alert">
              {error}
            </p>
          ) : null}
          <div className="form-actions">
            <button className="cta-link" type="submit" disabled={busy}>
              {busy ? "Logging in..." : "Log in"}
              <span aria-hidden="true">→</span>
            </button>
          </div>
          <p className="form-note">
            New here? <Link href="/onboarding">Create your shop</Link> - it takes
            two minutes.
          </p>
        </form>
      </div>
    </main>
  );
}
