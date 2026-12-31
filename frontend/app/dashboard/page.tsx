"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import {
  fetchBills,
  fetchCustomers,
  fetchOrders,
  fetchProducts,
  formatPaise,
  getSavedShop,
  ShopOrder,
} from "../lib/api";
import { ModuleIcon, icons } from "../icons";
import { CheckingLogin, DashboardShell, useSession } from "./shell";

const quickActions: {
  title: string;
  text: string;
  href: string;
  icon: keyof typeof icons;
}[] = [
  {
    title: "Add products",
    text: "Catalog, prices and stock counts",
    href: "/dashboard/products",
    icon: "inventory",
  },
  {
    title: "New bill",
    text: "Cash, UPI or udhaar at the counter",
    href: "/dashboard/billing",
    icon: "billing",
  },
  {
    title: "New order",
    text: "WhatsApp and Instagram orders in one inbox",
    href: "/dashboard/orders",
    icon: "orders",
  },
  {
    title: "Customers and udhaar",
    text: "Digital khata with every due and payment",
    href: "/dashboard/customers",
    icon: "udhaar",
  },
];

export default function DashboardPage() {
  const user = useSession();
  const [orders, setOrders] = useState<ShopOrder[] | null>(null);
  const [salesTodayPaise, setSalesTodayPaise] = useState<number | null>(null);
  const [lowStockCount, setLowStockCount] = useState<number | null>(null);
  const [udhaarPaise, setUdhaarPaise] = useState<number | null>(null);

  useEffect(() => {
    if (!user) return;
    const slug = user.shopSlug;
    // Each stat loads independently: a role that cannot see reports or
    // customers still gets the rest of the dashboard, with "-" only
    // where the backend refused.
    fetchOrders(slug)
      .then((list) =>
        setOrders([...list].sort((a, b) => b.orderNumber - a.orderNumber)),
      )
      .catch(() => setOrders([]));
    fetchBills(slug)
      .then((bills) =>
        setSalesTodayPaise(
          bills
            .filter(
              (bill) =>
                new Date(bill.createdAt).toDateString() ===
                new Date().toDateString(),
            )
            .reduce((sum, bill) => sum + bill.totalPaise, 0),
        ),
      )
      .catch(() => setSalesTodayPaise(null));
    fetchProducts(slug)
      .then((products) =>
        setLowStockCount(
          products.filter((product) => product.stockQuantity <= 5).length,
        ),
      )
      .catch(() => setLowStockCount(null));
    fetchCustomers(slug, true)
      .then((customers) =>
        setUdhaarPaise(
          customers.reduce(
            (sum, customer) => sum + customer.outstandingDuePaise,
            0,
          ),
        ),
      )
      .catch(() => setUdhaarPaise(null));
  }, [user]);

  if (!user) return <CheckingLogin label="Dashboard" />;

  const shopLabel = getSavedShop()?.name ?? user.shopSlug;
  const ordersToday =
    orders === null
      ? null
      : orders.filter(
          (order) =>
            new Date(order.createdAt).toDateString() ===
            new Date().toDateString(),
        ).length;

  const stats: {
    label: string;
    hint: string;
    icon: keyof typeof icons;
    value: string;
    href: string;
  }[] = [
    {
      label: "Today's sales",
      hint: "From POS billing",
      icon: "sales",
      value: salesTodayPaise === null ? "—" : formatPaise(salesTodayPaise),
      href: "/dashboard/billing",
    },
    {
      label: "Orders today",
      hint: "Walk-in, Instagram, WhatsApp",
      icon: "orders",
      value: ordersToday === null ? "—" : String(ordersToday),
      href: "/dashboard/orders",
    },
    {
      label: "Low-stock items",
      hint: "Needs reorder",
      icon: "alert",
      value: lowStockCount === null ? "—" : String(lowStockCount),
      href: "/dashboard/products",
    },
    {
      label: "Udhaar due",
      hint: "Customer balances",
      icon: "udhaar",
      value: udhaarPaise === null ? "—" : formatPaise(udhaarPaise),
      href: "/dashboard/customers",
    },
  ];

  return (
    <DashboardShell
      user={user}
      active="/dashboard"
      title={`Good day, ${shopLabel}.`}
      subtitle="Sales, stock, orders, and udhaar - your whole dukaan at a glance."
    >
      <div className="stat-grid">
        {stats.map((stat) => (
          <Link className="stat-card glass stat-link" href={stat.href} key={stat.label}>
            <div className="stat-top">
              <p className="stat-label">{stat.label}</p>
              <span className="stat-icon">
                <ModuleIcon name={stat.icon} />
              </span>
            </div>
            <p className="stat-value">{stat.value}</p>
            <p className="stat-hint">{stat.hint}</p>
          </Link>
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
            No orders yet. Create one from the order inbox, or share your
            storefront link so customers can browse your catalog.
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
    </DashboardShell>
  );
}
