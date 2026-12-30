"use client";

import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import {
  apiFetch,
  clearSession,
  fetchOrders,
  formatPaise,
  getSavedShop,
  getToken,
  OrderStatus,
  SessionUser,
  ShopOrder,
  updateOrderStatus,
} from "../../lib/api";
import { ModuleIcon } from "../../icons";

const FILTERS: ("ALL" | OrderStatus)[] = [
  "ALL",
  "PENDING",
  "CONFIRMED",
  "READY",
  "DELIVERED",
  "CANCELLED",
];

/** The one forward step the shopkeeper takes next, if any. */
const NEXT_STEP: Partial<Record<OrderStatus, { status: OrderStatus; label: string }>> = {
  PENDING: { status: "CONFIRMED", label: "Confirm order" },
  CONFIRMED: { status: "READY", label: "Mark ready" },
  READY: { status: "DELIVERED", label: "Mark delivered" },
};

export default function OrdersPage() {
  const router = useRouter();
  const [user, setUser] = useState<SessionUser | null>(null);
  const [orders, setOrders] = useState<ShopOrder[] | null>(null);
  const [filter, setFilter] = useState<(typeof FILTERS)[number]>("ALL");
  const [error, setError] = useState("");
  const [busyId, setBusyId] = useState("");

  const load = useCallback(async (shopSlug: string) => {
    try {
      const list = await fetchOrders(shopSlug);
      setOrders([...list].sort((a, b) => b.orderNumber - a.orderNumber));
      setError("");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not load orders.");
    }
  }, []);

  useEffect(() => {
    const token = getToken();
    if (!token) {
      router.replace("/login");
      return;
    }
    apiFetch<SessionUser>("/api/auth/me", {
      headers: { Authorization: `Bearer ${token}` },
    })
      .then((me) => {
        setUser(me);
        return load(me.shopSlug);
      })
      .catch(() => {
        clearSession();
        router.replace("/login");
      });
  }, [load, router]);

  async function move(order: ShopOrder, status: OrderStatus) {
    if (!user) return;
    setBusyId(order.id);
    setError("");
    try {
      const updated = await updateOrderStatus(user.shopSlug, order.id, status);
      setOrders((current) =>
        (current ?? []).map((item) => (item.id === updated.id ? updated : item)),
      );
    } catch (err) {
      setError(
        err instanceof Error ? err.message : "That status change was refused.",
      );
    } finally {
      setBusyId("");
    }
  }

  if (!user) {
    return (
      <main>
        <section className="success-card glass">
          <p className="eyebrow">Orders</p>
          <h1>Checking your login...</h1>
        </section>
      </main>
    );
  }

  const shopLabel = getSavedShop()?.name ?? user.shopSlug;
  const visible = (orders ?? []).filter(
    (order) => filter === "ALL" || order.status === filter,
  );
  const openCount = (orders ?? []).filter(
    (order) => order.status !== "DELIVERED" && order.status !== "CANCELLED",
  ).length;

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
            <li>
              <Link className="nav-link" href="/dashboard">
                <ModuleIcon name="overview" />
                Overview
              </Link>
            </li>
            <li>
              <Link className="nav-link nav-link-active" href="/dashboard/orders" aria-current="page">
                <ModuleIcon name="orders" />
                Orders
              </Link>
            </li>
          </ul>
        </nav>
        <div className="sidebar-card">
          <strong>Stock moves on confirm</strong>
          <p>
            A pending order does not block inventory. Confirming deducts stock,
            and cancelling a confirmed order puts it back.
          </p>
        </div>
      </aside>

      <section className="dashboard-main">
        <header className="dashboard-header glass">
          <div>
            <p className="eyebrow">Orders</p>
            <h1 className="dashboard-title">
              Order <span className="gradient-text">inbox.</span>
            </h1>
            <p className="dashboard-subtitle">
              {orders === null
                ? "Loading your orders..."
                : `${openCount} open of ${orders.length} orders for ${shopLabel}.`}
            </p>
          </div>
          <button
            className="secondary-link logout-button"
            type="button"
            onClick={() => load(user.shopSlug)}
          >
            Refresh
          </button>
        </header>

        <div className="order-filters" role="group" aria-label="Filter by status">
          {FILTERS.map((item) => (
            <button
              key={item}
              type="button"
              className={filter === item ? "order-filter order-filter-active" : "order-filter"}
              onClick={() => setFilter(item)}
            >
              {item === "ALL" ? "All" : item.charAt(0) + item.slice(1).toLowerCase()}
            </button>
          ))}
        </div>

        {error ? (
          <p className="form-error" role="alert">
            {error}
          </p>
        ) : null}

        <article className="panel glass">
          {orders === null && !error ? (
            <p className="empty-state">Loading orders from the backend...</p>
          ) : visible.length === 0 ? (
            <p className="empty-state">
              No {filter === "ALL" ? "" : `${filter.toLowerCase()} `}orders yet.
              New orders will appear here with their status.
            </p>
          ) : (
            <div className="order-list">
              {visible.map((order) => {
                const next = NEXT_STEP[order.status];
                const canCancel =
                  order.status === "PENDING" || order.status === "CONFIRMED";
                return (
                  <article className="order-card" key={order.id}>
                    <div className="order-card-head">
                      <div>
                        <strong>Order #{order.orderNumber}</strong>
                        <small>
                          {order.customerName}
                          {order.customerPhone ? ` · ${order.customerPhone}` : ""} ·{" "}
                          {new Date(order.createdAt).toLocaleString("en-IN", {
                            day: "numeric",
                            month: "short",
                            hour: "numeric",
                            minute: "2-digit",
                          })}
                        </small>
                      </div>
                      <span className={`order-status order-status-${order.status.toLowerCase()}`}>
                        {order.status}
                      </span>
                    </div>
                    <ul className="order-lines">
                      {order.lines.map((line) => (
                        <li key={line.sku}>
                          <span>
                            {line.productName} × {line.quantity}
                          </span>
                          <span>{formatPaise(line.lineTotalPaise)}</span>
                        </li>
                      ))}
                    </ul>
                    <div className="order-card-foot">
                      <strong>{formatPaise(order.totalPaise)}</strong>
                      <span className="order-actions">
                        {canCancel ? (
                          <button
                            type="button"
                            className="order-cancel"
                            disabled={busyId === order.id}
                            onClick={() => move(order, "CANCELLED")}
                          >
                            Cancel
                          </button>
                        ) : null}
                        {next ? (
                          <button
                            type="button"
                            className="order-next"
                            disabled={busyId === order.id}
                            onClick={() => move(order, next.status)}
                          >
                            {busyId === order.id ? "Saving..." : next.label}
                          </button>
                        ) : null}
                      </span>
                    </div>
                  </article>
                );
              })}
            </div>
          )}
        </article>
      </section>
    </div>
  );
}
