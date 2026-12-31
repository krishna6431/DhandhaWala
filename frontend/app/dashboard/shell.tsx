"use client";

import Link from "next/link";
import { ReactNode, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import {
  apiFetch,
  clearSession,
  getSavedShop,
  getToken,
  logout,
  SessionUser,
} from "../lib/api";
import { ModuleIcon, icons } from "../icons";

/**
 * One shell for every dashboard page: login guard, sidebar with real
 * routes, logout. Pages only render their own content, so a new module
 * is one nav entry plus one page - never another copy of the sidebar.
 */
export function useSession(): SessionUser | null {
  const router = useRouter();
  const [user, setUser] = useState<SessionUser | null>(null);

  useEffect(() => {
    if (!getToken()) {
      router.replace("/login");
      return;
    }
    apiFetch<SessionUser>("/api/auth/me")
      .then(setUser)
      .catch(() => {
        clearSession();
        router.replace("/login");
      });
  }, [router]);

  return user;
}

export function CheckingLogin({ label }: { label: string }) {
  return (
    <main>
      <section className="success-card glass">
        <p className="eyebrow">{label}</p>
        <h1>Checking your login...</h1>
      </section>
    </main>
  );
}

const NAV: { label: string; href: string; icon: keyof typeof icons }[] = [
  { label: "Overview", href: "/dashboard", icon: "overview" },
  { label: "Inventory", href: "/dashboard/products", icon: "inventory" },
  { label: "Billing", href: "/dashboard/billing", icon: "billing" },
  { label: "Orders", href: "/dashboard/orders", icon: "orders" },
  { label: "Customers and udhaar", href: "/dashboard/customers", icon: "udhaar" },
  { label: "Staff", href: "/dashboard/staff", icon: "udhaar" },
];

export function DashboardShell({
  user,
  active,
  title,
  subtitle,
  children,
}: {
  user: SessionUser;
  active: string;
  title: string;
  subtitle: string;
  children: ReactNode;
}) {
  const router = useRouter();
  const shopLabel = getSavedShop()?.name ?? user.shopSlug;

  async function handleLogout() {
    await logout();
    router.replace("/login");
  }

  return (
    <div className="dashboard">
      <aside className="sidebar glass">
        <Link className="brand" href="/">
          <span className="brand-mark" aria-hidden="true">
            D
          </span>
          DhandhaWala
        </Link>
        <p className="shop-name">{shopLabel}</p>
        <nav aria-label="Dashboard">
          <ul className="nav-list">
            {NAV.map((item) => (
              <li key={item.href}>
                <Link
                  className={
                    item.href === active ? "nav-link nav-link-active" : "nav-link"
                  }
                  href={item.href}
                  aria-current={item.href === active ? "page" : undefined}
                >
                  <ModuleIcon name={item.icon} />
                  {item.label}
                </Link>
              </li>
            ))}
            <li>
              <Link className="nav-link" href={`/shop/${user.shopSlug}`}>
                <ModuleIcon name="storefront" />
                Storefront
              </Link>
            </li>
          </ul>
        </nav>
        <div className="sidebar-card">
          <strong>Share your storefront</strong>
          <p>
            Send dhandhawala.vercel.app/shop/{user.shopSlug} on WhatsApp or
            Instagram - customers see your catalog and prices, no login.
          </p>
          <Link href={`/shop/${user.shopSlug}`}>Open storefront →</Link>
        </div>
      </aside>

      <section className="dashboard-main">
        <header className="dashboard-header glass">
          <div>
            <p className="eyebrow">Dashboard</p>
            <h1 className="dashboard-title">{title}</h1>
            <p className="dashboard-subtitle">{subtitle}</p>
          </div>
          <span className="status-pill">
            {user.email} · {user.role}
          </span>
          <button
            className="secondary-link logout-button"
            type="button"
            onClick={handleLogout}
          >
            Log out
          </button>
        </header>
        {children}
      </section>
    </div>
  );
}
