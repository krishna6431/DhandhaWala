"use client";

import { FormEvent, useCallback, useEffect, useRef, useState } from "react";
import {
  createOrder,
  fetchOrders,
  fetchProducts,
  formatPaise,
  OrderStatus,
  Product,
  ShopOrder,
  updateOrderStatus,
} from "../../lib/api";
import { CartLine, CartPicker } from "../cart";
import { CheckingLogin, DashboardShell, useSession } from "../shell";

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
  const user = useSession();
  const [orders, setOrders] = useState<ShopOrder[] | null>(null);
  const [products, setProducts] = useState<Product[]>([]);
  const [filter, setFilter] = useState<(typeof FILTERS)[number]>("ALL");
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [busyId, setBusyId] = useState("");
  const [cart, setCart] = useState<CartLine[]>([]);
  const [customer, setCustomer] = useState({ name: "", phone: "" });
  const [creating, setCreating] = useState(false);
  // One idempotency key per order attempt: kept across retries of the
  // same attempt (network drop, double tap) so the backend replays
  // instead of duplicating, replaced only after a success.
  const idempotencyKey = useRef<string>(crypto.randomUUID());

  const load = useCallback(async (shopSlug: string) => {
    try {
      const list = await fetchOrders(shopSlug);
      setOrders([...list].sort((a, b) => b.orderNumber - a.orderNumber));
      setError("");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not load orders.");
    }
    try {
      setProducts(await fetchProducts(shopSlug));
    } catch {
      setProducts([]);
    }
  }, []);

  useEffect(() => {
    if (user) load(user.shopSlug);
  }, [user, load]);

  if (!user) return <CheckingLogin label="Orders" />;

  async function create(event: FormEvent) {
    event.preventDefault();
    if (!user || cart.length === 0) return;
    setCreating(true);
    setError("");
    setNotice("");
    try {
      const order = await createOrder(
        user.shopSlug,
        {
          customerName: customer.name.trim(),
          customerPhone: customer.phone.trim(),
          items: cart,
        },
        idempotencyKey.current,
      );
      idempotencyKey.current = crypto.randomUUID();
      setOrders((current) => [
        order,
        ...(current ?? []).filter((item) => item.id !== order.id),
      ]);
      setCart([]);
      setCustomer({ name: "", phone: "" });
      setNotice(
        `Order #${order.orderNumber} created for ${order.customerName} - ${formatPaise(order.totalPaise)}, pending confirmation.`,
      );
    } catch (err) {
      setError(
        err instanceof Error
          ? err.message
          : "Could not create the order. Retrying is safe - it will not duplicate.",
      );
    } finally {
      setCreating(false);
    }
  }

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

  const visible = (orders ?? []).filter(
    (order) => filter === "ALL" || order.status === filter,
  );
  const openCount = (orders ?? []).filter(
    (order) => order.status !== "DELIVERED" && order.status !== "CANCELLED",
  ).length;

  return (
    <DashboardShell
      user={user}
      active="/dashboard/orders"
      title="Order inbox."
      subtitle={
        orders === null
          ? "Loading your orders..."
          : `${openCount} open of ${orders.length} orders. Stock moves on confirm, not on creation.`
      }
    >
      {error && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}
      {notice && <p className="form-success">{notice}</p>}

      <article className="panel glass">
        <div className="panel-head">
          <h2>New order</h2>
          <button
            type="button"
            className="order-filter"
            onClick={() => load(user.shopSlug)}
          >
            Refresh
          </button>
        </div>
        <form onSubmit={create}>
          <div className="module-form">
            <label>
              Customer name
              <input
                required
                value={customer.name}
                onChange={(e) => setCustomer({ ...customer, name: e.target.value })}
                placeholder="Priya Sharma"
              />
            </label>
            <label>
              Customer phone
              <input
                inputMode="tel"
                value={customer.phone}
                onChange={(e) =>
                  setCustomer({ ...customer, phone: e.target.value })
                }
                placeholder="9810012345"
              />
            </label>
          </div>
          <CartPicker products={products} cart={cart} onChange={setCart} />
          <button
            className="cta-link"
            type="submit"
            disabled={creating || cart.length === 0}
          >
            {creating ? "Creating order..." : "Create order"}
          </button>
        </form>
      </article>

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

      <article className="panel glass">
        {orders === null && !error ? (
          <p className="empty-state">Loading orders from the backend...</p>
        ) : visible.length === 0 ? (
          <p className="empty-state">
            No {filter === "ALL" ? "" : `${filter.toLowerCase()} `}orders yet.
            Create one above and it will appear here with its status.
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
                  <small>
                    {order.source === "STOREFRONT" ? "🛒 Store page" : "Dashboard"} ·{" "}
                    {order.paymentMethod}
                    {order.deliveryFeePaise > 0
                      ? ` · delivery ${formatPaise(order.deliveryFeePaise)}`
                      : ""}
                    {order.deliveryAddress ? ` · 📍 ${order.deliveryAddress}` : ""}
                    {order.note ? ` · 📝 ${order.note}` : ""}
                  </small>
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
                      {canCancel && (
                        <button
                          type="button"
                          className="order-cancel"
                          disabled={busyId === order.id}
                          onClick={() => move(order, "CANCELLED")}
                        >
                          Cancel
                        </button>
                      )}
                      {next && (
                        <button
                          type="button"
                          className="order-next"
                          disabled={busyId === order.id}
                          onClick={() => move(order, next.status)}
                        >
                          {busyId === order.id ? "Saving..." : next.label}
                        </button>
                      )}
                    </span>
                  </div>
                </article>
              );
            })}
          </div>
        )}
      </article>
    </DashboardShell>
  );
}
