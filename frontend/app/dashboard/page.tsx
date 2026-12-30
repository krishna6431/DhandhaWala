"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import {
  apiFetch,
  clearSession,
  logout,
  fetchOrders,
  formatPaise,
  getSavedShop,
  getToken,
  SessionUser,
  ShopOrder,
} from "../lib/api";
import { ModuleIcon, icons } from "../icons";

const navItems: { label: string; href: string; active: boolean; icon: keyof typeof icons }[] = [
  { label: "Overview", href: "/dashboard", active: true, icon: "overview" },
  { label: "Inventory", href: "/dashboard", active: false, icon: "inventory" },
  { label: "Billing", href: "/dashboard", active: false, icon: "billing" },
  { label: "Orders", href: "/dashboard/orders", active: false, icon: "orders" },
  { label: "Customers and udhaar", href: "/dashboard", active: false, icon: "udhaar" },
  { label: "Storefront", href: "/dashboard", active: false, icon: "storefront" },
  { label: "AI assistant", href: "/dashboard", active: false, icon: "ai" },
];

const stats: { label: string; hint: string; icon: keyof typeof icons }[] = [
  { label: "Today's sales", hint: "From POS billing", icon: "sales" },
  { label: "Orders today", hint: "Walk-in, Instagram, WhatsApp", icon: "orders" },
  { label: "Low-stock items", hint: "Needs reorder", icon: "alert" },
  { label: "Udhaar due", hint: "Customer balances", icon: "udhaar" },
];

const quickActions: {
  title: string;
  text: string;
  href: string;
  icon: keyof typeof icons;
}[] = [
  {
    title: "Set up your shop",
    text: "Name, shop type and UPI ID in two minutes",
    href: "/onboarding",
    icon: "storefront",
  },
  {
    title: "Add products",
    text: "Catalog, prices and stock counts",
    href: "/dashboard",
    icon: "inventory",
  },
  {
    title: "New bill",
    text: "GST invoice with UPI or udhaar",
    href: "/dashboard",
    icon: "billing",
  },
  {
    title: "Share storefront",
    text: "Send your catalog link on WhatsApp",
    href: "/dashboard",
    icon: "ai",
  },
];

export default function DashboardPage() {
  const router = useRouter();
  const [user, setUser] = useState<SessionUser | null>(null);
  const [checked, setChecked] = useState(false);
  const [orders, setOrders] = useState<ShopOrder[] | null>(null);

  useEffect(() => {
    const token = getToken();
    if (!token) {
      router.replace("/login");
      return;
    }
    apiFetch<SessionUser>("/api/auth/me", {
      headers: { Authorization: `Bearer ${token}` },
    })
      .then(async (me) => {
        setUser(me);
        setChecked(true);
        try {
          const list = await fetchOrders(me.shopSlug);
          setOrders([...list].sort((a, b) => b.orderNumber - a.orderNumber));
        } catch {
          setOrders([]);
        }
      })
      .catch(() => {
        clearSession();
        router.replace("/login");
      });
  }, [router]);

  if (!checked) {
    return (
      <main>
        <section className="success-card glass">
          <p className="eyebrow">Dashboard</p>
          <h1>Checking your login...</h1>
        </section>
      </main>
    );
  }

  const shop = getSavedShop();
  const shopLabel = shop?.name ?? user?.shopSlug ?? "Your shop";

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
            {navItems.map((item) => (
              <li key={item.label}>
                <Link
                  className={item.active ? "nav-link nav-link-active" : "nav-link"}
                  href={item.href}
                  aria-current={item.active ? "page" : undefined}
                >
                  <ModuleIcon name={item.icon} />
                  {item.label}
                </Link>
              </li>
            ))}
          </ul>
        </nav>
        <div className="sidebar-card">
          <strong>Grow with AI</strong>
          <p>Turn product photos into ready-to-post listings and draft customer replies in seconds.</p>
          <Link href="/onboarding">Set up your shop →</Link>
        </div>
      </aside>

      <section className="dashboard-main">
        <header className="dashboard-header glass">
          <div>
            <p className="eyebrow">Dashboard</p>
            <h1 className="dashboard-title">
              Good day, <span className="gradient-text">{shopLabel}.</span>
            </h1>
            <p className="dashboard-subtitle">
              Sales, stock, orders, and udhaar - your whole dukaan at a glance.
            </p>
          </div>
          <span className="status-pill">{user?.email}</span>
          <button className="secondary-link logout-button" type="button" onClick={handleLogout}>
            Log out
          </button>
        </header>

        <div className="stat-grid">
          {stats.map((stat) => (
            <article className="stat-card glass" key={stat.label}>
              <div className="stat-top">
                <p className="stat-label">{stat.label}</p>
                <span className="stat-icon">
                  <ModuleIcon name={stat.icon} />
                </span>
              </div>
              <p className="stat-value">
                {stat.label === "Orders today" && orders !== null
                  ? orders.filter(
                      (order) =>
                        new Date(order.createdAt).toDateString() ===
                        new Date().toDateString(),
                    ).length
                  : "—"}
              </p>
              <p className="stat-hint">{stat.hint}</p>
            </article>
          ))}
        </div>

        <article className="panel glass">
          <div className="panel-head">
            <h2>Quick actions</h2>
            <span className="live-pill">Start here</span>
          </div>
          <div className="quick-actions">
            {quickActions.map((action) => (
              <Link className="quick-action" href={action.href} key={action.title}>
                <span className="row-icon">
                  <ModuleIcon name={action.icon} />
                </span>
                <span>
                  <strong>{action.title}</strong>
                  <small>{action.text}</small>
                </span>
              </Link>
            ))}
          </div>
        </article>

        <article className="panel glass">
          <div className="panel-head">
            <h2>Recent orders</h2>
            <Link className="live-pill" href="/dashboard/orders">
              Open order inbox
            </Link>
          </div>
          {orders === null ? (
            <p className="empty-state">Loading orders...</p>
          ) : orders.length === 0 ? (
            <p className="empty-state">
              No orders yet. Orders from your shop, Instagram, and WhatsApp will
              show up here.
            </p>
          ) : (
            <div className="order-list">
              {orders.slice(0, 5).map((order) => (
                <article className="order-card" key={order.id}>
                  <div className="order-card-head">
                    <div>
                      <strong>Order #{order.orderNumber}</strong>
                      <small>
                        {order.customerName} · {formatPaise(order.totalPaise)}
                      </small>
                    </div>
                    <span
                      className={`order-status order-status-${order.status.toLowerCase()}`}
                    >
                      {order.status}
                    </span>
                  </div>
                </article>
              ))}
            </div>
          )}
        </article>
      </section>
    </div>
  );
}
