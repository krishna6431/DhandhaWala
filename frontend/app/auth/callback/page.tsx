"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { saveSession } from "../../lib/api";

/**
 * Landing page after Google sign-in. The backend redirects here with the
 * session token in the URL fragment (#token=...), which browsers never
 * send to servers. We save it, scrub it from the address bar, and open
 * the dashboard.
 */
export default function AuthCallbackPage() {
  const router = useRouter();
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    const params = new URLSearchParams(window.location.hash.replace(/^#/, ""));
    const token = params.get("token");
    const email = params.get("email");
    const shopSlug = params.get("shopSlug");
    const role = params.get("role");
    const id = params.get("id");
    if (!token || !email || !shopSlug || !role || !id) {
      setFailed(true);
      return;
    }
    saveSession(token, { id, email, shopSlug, role });
    window.history.replaceState(null, "", "/auth/callback");
    router.replace("/dashboard");
  }, [router]);

  return (
    <main>
      <section className="success-card glass">
        <p className="eyebrow">Google sign-in</p>
        {failed ? (
          <>
            <h1>
              That sign-in link <span className="gradient-text">did not work.</span>
            </h1>
            <p className="subtext">Please try logging in again.</p>
            <div className="cta-row">
              <Link className="cta-link" href="/login">
                Back to login
                <span aria-hidden="true">→</span>
              </Link>
            </div>
          </>
        ) : (
          <h1>
            Signing you <span className="gradient-text">in...</span>
          </h1>
        )}
      </section>
    </main>
  );
}
