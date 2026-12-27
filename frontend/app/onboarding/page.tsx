"use client";

import Link from "next/link";
import { FormEvent, useEffect, useMemo, useState } from "react";
import { ApiError, apiFetch, completeGoogleSignup, login, saveShop } from "../lib/api";

type ShopType = "kirana" | "instagram" | "general";

const apiShopType: Record<ShopType, string> = {
  kirana: "KIRANA",
  instagram: "INSTAGRAM_SELLER",
  general: "GENERAL",
};

const shopTypes: { value: ShopType; label: string; hint: string }[] = [
  { value: "kirana", label: "Kirana / grocery shop", hint: "Inventory, billing and udhaar first" },
  { value: "instagram", label: "Instagram seller", hint: "Storefront link and orders first" },
  { value: "general", label: "General store", hint: "A bit of everything" },
];

const benefits = [
  {
    title: "Storefront link in minutes",
    text: "Share one catalog link on Instagram and WhatsApp and start taking orders.",
  },
  {
    title: "Billing, UPI and udhaar together",
    text: "GST invoices at the counter, UPI collections, and a digital khata for dues.",
  },
  {
    title: "AI does the boring work",
    text: "Product listings from photos, receipt reading, and drafted customer replies.",
  },
];

function toSlug(name: string) {
  return name
    .toLowerCase()
    .trim()
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "");
}

export default function OnboardingPage() {
  const [step, setStep] = useState(1);
  const [shopName, setShopName] = useState("");
  const [ownerName, setOwnerName] = useState("");
  const [shopType, setShopType] = useState<ShopType>("kirana");
  const [city, setCity] = useState("");
  const [upiId, setUpiId] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [saved, setSaved] = useState(false);
  // Set when arriving from "Continue with Google" as a brand-new user:
  // Google already proved the email, so no email/password fields needed.
  const [pendingToken, setPendingToken] = useState("");

  useEffect(() => {
    const params = new URLSearchParams(window.location.hash.replace(/^#/, ""));
    const token = params.get("pendingToken");
    if (token) {
      setPendingToken(token);
      window.history.replaceState(null, "", "/onboarding");
    }
  }, []);

  const slug = useMemo(() => toSlug(shopName) || "your-shop", [shopName]);
  const canContinue = shopName.trim().length > 1 && ownerName.trim().length > 1;

  async function handleSubmit(event: FormEvent) {
    event.preventDefault();
    setError("");
    setBusy(true);
    try {
      // 1. Create the shop on the backend, 2. register the owner account
      // for that shop, 3. log in so the dashboard opens authenticated.
      const shop = await apiFetch<{ slug: string }>("/api/shops", {
        method: "POST",
        body: JSON.stringify({
          name: shopName.trim(),
          ownerName: ownerName.trim(),
          type: apiShopType[shopType],
          city: city.trim(),
          upiId: upiId.trim() || null,
        }),
      });
      saveShop(shop);
      if (pendingToken) {
        await completeGoogleSignup(pendingToken, shop.slug);
        setSaved(true);
        return;
      }
      try {
        await apiFetch("/api/auth/register", {
          method: "POST",
          body: JSON.stringify({
            email: email.trim(),
            password,
            shopSlug: shop.slug,
            role: "OWNER",
          }),
        });
      } catch (err) {
        // Email already registered: fall through to login with the same
        // password instead of stranding the user after shop creation.
        if (!(err instanceof ApiError && err.status === 409)) throw err;
      }
      await login(email.trim(), password);
      setSaved(true);
    } catch (err) {
      setError(
        err instanceof ApiError && err.status === 409
          ? "A shop with this name already exists. Try a slightly different shop name, or log in if it is yours."
          : err instanceof Error
            ? err.message
            : "Shop creation failed. Try again.",
      );
    } finally {
      setBusy(false);
    }
  }

  if (saved) {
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
            <Link href="/dashboard">Dashboard</Link>
          </nav>
        </header>
        <section className="success-card glass">
          <span className="success-mark" aria-hidden="true">
            ✓
          </span>
          <p className="eyebrow">Shop created</p>
          <h1>
            {shopName} is <span className="gradient-text">ready.</span>
          </h1>
          <p className="subtext">
            Your storefront link will be dhandhawala.vercel.app/shop/{slug}. You
            are logged in as the owner - next, add your first products.
          </p>
          <div className="cta-row">
            <Link className="cta-link" href="/dashboard">
              Open the dashboard
              <span aria-hidden="true">→</span>
            </Link>
            <Link className="secondary-link" href="/">
              Back to home
            </Link>
          </div>
        </section>
      </main>
    );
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
          <Link href="/login">Login</Link>
          <Link className="topnav-cta" href="/">
            Home
          </Link>
        </nav>
      </header>

      <div className="onboarding-layout">
        <section className="onboarding-intro">
          <p className="eyebrow">Set up your shop</p>
          <h1>
            Two minutes, and your dukaan is <span className="gradient-text">online.</span>
          </h1>
          <p className="subtext">
            Tell us about your shop and get a storefront link, billing, inventory,
            and udhaar tracking in one dashboard.
          </p>
          <ul className="benefits">
            {benefits.map((benefit) => (
              <li key={benefit.title}>
                <span className="benefit-check" aria-hidden="true">
                  ✓
                </span>
                <span>
                  <strong>{benefit.title}</strong>
                  <br />
                  {benefit.text}
                </span>
              </li>
            ))}
          </ul>
        </section>

        <form className="onboarding-form glass" onSubmit={handleSubmit}>
          <div>
            <p className="form-step-label">Step {step} of 2</p>
            <div
              className="progress-track"
              role="progressbar"
              aria-valuemin={1}
              aria-valuemax={2}
              aria-valuenow={step}
              aria-label="Onboarding progress"
            >
              <div
                className="progress-fill"
                style={{ width: step === 1 ? "50%" : "100%" }}
              />
            </div>
          </div>

          {step === 1 ? (
            <>
              <label>
                Shop name
                <input
                  value={shopName}
                  onChange={(event) => setShopName(event.target.value)}
                  placeholder="Sharma Kirana Store"
                  required
                />
              </label>
              <label>
                Your name
                <input
                  value={ownerName}
                  onChange={(event) => setOwnerName(event.target.value)}
                  placeholder="Owner name"
                  required
                />
              </label>
              <fieldset>
                <legend>What kind of shop is it?</legend>
                {shopTypes.map((type) => (
                  <label className="choice" key={type.value}>
                    <input
                      type="radio"
                      name="shopType"
                      value={type.value}
                      checked={shopType === type.value}
                      onChange={() => setShopType(type.value)}
                    />
                    <span>
                      <strong>{type.label}</strong>
                      <small>{type.hint}</small>
                    </span>
                  </label>
                ))}
              </fieldset>
              <div className="form-actions">
                <button
                  className="cta-link"
                  type="button"
                  disabled={!canContinue}
                  onClick={() => setStep(2)}
                >
                  Continue
                  <span aria-hidden="true">→</span>
                </button>
              </div>
            </>
          ) : (
            <>
              <label>
                City
                <input
                  value={city}
                  onChange={(event) => setCity(event.target.value)}
                  placeholder="Gurugram"
                  required
                />
              </label>
              <label>
                UPI ID for payments (optional)
                <input
                  value={upiId}
                  onChange={(event) => setUpiId(event.target.value)}
                  placeholder="yourshop@upi"
                />
              </label>
              {pendingToken ? (
                <p className="form-note">
                  You are signed in with Google - just finish your shop details.
                </p>
              ) : (
                <>
              <label>
                Email for login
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
                Create a password
                <input
                  type="password"
                  value={password}
                  onChange={(event) => setPassword(event.target.value)}
                  placeholder="At least 8 characters"
                  autoComplete="new-password"
                  minLength={8}
                  required
                />
              </label>
                </>
              )}
              <p className="storefront-preview">
                Storefront preview:{" "}
                <strong>dhandhawala.vercel.app/shop/{slug}</strong> - this is the
                link you will share on Instagram and WhatsApp.
              </p>
              {error ? (
                <p className="form-error" role="alert">
                  {error}
                </p>
              ) : null}
              <div className="form-actions">
                <button className="secondary-link" type="button" onClick={() => setStep(1)}>
                  Back
                </button>
                <button className="cta-link" type="submit" disabled={busy}>
                  {busy ? "Creating your shop..." : "Create my shop"}
                  <span aria-hidden="true">→</span>
                </button>
              </div>
              <p className="form-note">
                Already have a shop? <Link href="/login">Log in</Link>
              </p>
            </>
          )}
        </form>
      </div>
    </main>
  );
}
