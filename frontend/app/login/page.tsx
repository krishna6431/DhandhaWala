"use client";

import Link from "next/link";
import { FormEvent, Suspense, useEffect, useState } from "react";
import { useRouter, useSearchParams } from "next/navigation";
import {
  ApiError,
  AuthConfig,
  fetchAuthConfig,
  googleLoginUrl,
  login,
  requestOtp,
  verifyOtp,
} from "../lib/api";

function LoginForm() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [config, setConfig] = useState<AuthConfig | null>(null);
  const [mode, setMode] = useState<"password" | "otp">("password");
  const [otpSent, setOtpSent] = useState(false);
  const [otpCode, setOtpCode] = useState("");
  const [notice, setNotice] = useState("");

  useEffect(() => {
    const oauthError = searchParams.get("error");
    if (oauthError) setError(oauthError);
    // Only show Google/OTP options the backend has actually configured.
    fetchAuthConfig()
      .then(setConfig)
      .catch(() => setConfig(null));
  }, [searchParams]);

  async function handlePasswordSubmit(event: FormEvent) {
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

  async function handleOtpRequest(event: FormEvent) {
    event.preventDefault();
    setError("");
    setNotice("");
    setBusy(true);
    try {
      const message = await requestOtp(email.trim());
      setNotice(message);
      setOtpSent(true);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not send the code. Try again.");
    } finally {
      setBusy(false);
    }
  }

  async function handleOtpVerify(event: FormEvent) {
    event.preventDefault();
    setError("");
    setBusy(true);
    try {
      const result = await verifyOtp(email.trim(), otpCode.trim());
      if ("pendingToken" in result) {
        // New email: code proved ownership, now create the shop.
        router.push(
          `/onboarding#pendingToken=${encodeURIComponent(result.pendingToken)}`,
        );
        return;
      }
      router.push("/dashboard");
    } catch (err) {
      setError(err instanceof Error ? err.message : "That code did not work. Try again.");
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

        <div className="onboarding-form glass">
          {config?.googleLogin ? (
            <>
              <a className="secondary-link" href={googleLoginUrl()}>
                Continue with Google
              </a>
              <p className="form-note">or use your email below</p>
            </>
          ) : null}

          {config?.emailOtpLogin ? (
            <div className="form-actions" role="tablist" aria-label="Login method">
              <button
                className={mode === "password" ? "cta-link" : "secondary-link"}
                type="button"
                onClick={() => setMode("password")}
              >
                Password
              </button>
              <button
                className={mode === "otp" ? "cta-link" : "secondary-link"}
                type="button"
                onClick={() => setMode("otp")}
              >
                Email code
              </button>
            </div>
          ) : null}

          {mode === "password" ? (
            <form onSubmit={handlePasswordSubmit}>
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
            </form>
          ) : !otpSent ? (
            <form onSubmit={handleOtpRequest}>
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
              {error ? (
                <p className="form-error" role="alert">
                  {error}
                </p>
              ) : null}
              <div className="form-actions">
                <button className="cta-link" type="submit" disabled={busy}>
                  {busy ? "Sending code..." : "Email me a code"}
                  <span aria-hidden="true">→</span>
                </button>
              </div>
            </form>
          ) : (
            <form onSubmit={handleOtpVerify}>
              {notice ? <p className="form-note">{notice}</p> : null}
              <label>
                6-digit code
                <input
                  inputMode="numeric"
                  autoComplete="one-time-code"
                  pattern="[0-9]{6}"
                  maxLength={6}
                  value={otpCode}
                  onChange={(event) => setOtpCode(event.target.value)}
                  placeholder="123456"
                  required
                />
              </label>
              {error ? (
                <p className="form-error" role="alert">
                  {error}
                </p>
              ) : null}
              <div className="form-actions">
                <button
                  className="secondary-link"
                  type="button"
                  onClick={() => {
                    setOtpSent(false);
                    setOtpCode("");
                  }}
                >
                  Use a different email
                </button>
                <button className="cta-link" type="submit" disabled={busy}>
                  {busy ? "Verifying..." : "Verify and log in"}
                  <span aria-hidden="true">→</span>
                </button>
              </div>
            </form>
          )}

          <p className="form-note">
            New here? <Link href="/onboarding">Create your shop</Link> - it takes
            two minutes.
          </p>
        </div>
      </div>
    </main>
  );
}

export default function LoginPage() {
  return (
    <Suspense>
      <LoginForm />
    </Suspense>
  );
}
