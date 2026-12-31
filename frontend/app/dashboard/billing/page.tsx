"use client";

import { FormEvent, useCallback, useEffect, useRef, useState } from "react";
import {
  Bill,
  createBill,
  Customer,
  fetchBills,
  fetchCustomers,
  fetchProducts,
  formatPaise,
  PaymentMethod,
  Product,
} from "../../lib/api";
import { CartLine, CartPicker } from "../cart";
import { CheckingLogin, DashboardShell, useSession } from "../shell";

const METHODS: { value: PaymentMethod; label: string }[] = [
  { value: "CASH", label: "Cash" },
  { value: "UPI", label: "UPI" },
  { value: "UDHAAR", label: "Udhaar" },
];

export default function BillingPage() {
  const user = useSession();
  const [products, setProducts] = useState<Product[]>([]);
  const [bills, setBills] = useState<Bill[] | null>(null);
  const [cart, setCart] = useState<CartLine[]>([]);
  const [method, setMethod] = useState<PaymentMethod>("CASH");
  const [customers, setCustomers] = useState<Customer[]>([]);
  const [customerId, setCustomerId] = useState("");
  const [customersHidden, setCustomersHidden] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [busy, setBusy] = useState(false);
  // One idempotency key per bill attempt: kept across retries of the
  // same attempt (network drop, double tap) so the backend replays
  // instead of duplicating, replaced only after a success.
  const idempotencyKey = useRef<string>(crypto.randomUUID());

  const load = useCallback(async (shopSlug: string) => {
    try {
      setProducts(await fetchProducts(shopSlug));
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not load products.");
    }
    try {
      setCustomers(await fetchCustomers(shopSlug));
      setCustomersHidden(false);
    } catch {
      // Staff can bill but customer phones/dues are manager-and-above,
      // so the udhaar picker stays hidden for them.
      setCustomers([]);
      setCustomersHidden(true);
    }
    try {
      const list = await fetchBills(shopSlug);
      setBills([...list].sort((a, b) => b.billNumber - a.billNumber));
    } catch {
      // Staff can create bills but not view reports; the bill form
      // still works, only the history stays hidden.
      setBills([]);
    }
  }, []);

  useEffect(() => {
    if (user) load(user.shopSlug);
  }, [user, load]);

  if (!user) return <CheckingLogin label="Billing" />;

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (!user || cart.length === 0) return;
    if (method === "UDHAAR" && !customerId) {
      setError("Pick a customer for the udhaar bill - the due goes to their khata.");
      return;
    }
    setBusy(true);
    setError("");
    setNotice("");
    try {
      const bill = await createBill(
        user.shopSlug,
        cart,
        method,
        method === "UDHAAR" ? customerId : undefined,
        idempotencyKey.current,
      );
      idempotencyKey.current = crypto.randomUUID();
      setBills((current) => [
        bill,
        ...(current ?? []).filter((item) => item.id !== bill.id),
      ]);
      setCart([]);
      const customer = customers.find((item) => item.id === bill.customerId);
      setNotice(
        bill.paymentMethod === "UDHAAR" && customer
          ? `Bill #${bill.billNumber} created - ${formatPaise(bill.totalPaise)} udhaar added to ${customer.name}'s khata. Stock updated.`
          : `Bill #${bill.billNumber} created - ${formatPaise(bill.totalPaise)} by ${bill.paymentMethod}. Stock updated.`,
      );
      if (bill.paymentMethod === "UDHAAR") {
        setCustomers(await fetchCustomers(user.shopSlug).catch(() => customers));
      }
      setProducts(await fetchProducts(user.shopSlug));
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not create the bill.");
    } finally {
      setBusy(false);
    }
  }

  const todayTotal = (bills ?? [])
    .filter(
      (bill) => new Date(bill.createdAt).toDateString() === new Date().toDateString(),
    )
    .reduce((sum, bill) => sum + bill.totalPaise, 0);

  return (
    <DashboardShell
      user={user}
      active="/dashboard/billing"
      title="Billing"
      subtitle="New bill at the counter - cash, UPI or udhaar. Stock moves with the bill."
    >
      {error && <p className="form-error">{error}</p>}
      {notice && <p className="form-success">{notice}</p>}

      <article className="panel glass">
        <div className="panel-head">
          <h2>New bill</h2>
          <span className="live-pill">Today {formatPaise(todayTotal)}</span>
        </div>
        <form onSubmit={submit}>
          <CartPicker products={products} cart={cart} onChange={setCart} />
          <div className="order-filters" role="group" aria-label="Payment method">
            {METHODS.map((item) => (
              <button
                key={item.value}
                type="button"
                className={
                  method === item.value
                    ? "order-filter order-filter-active"
                    : "order-filter"
                }
                onClick={() => setMethod(item.value)}
              >
                {item.label}
              </button>
            ))}
          </div>
          {method === "UDHAAR" &&
            (customers.length > 0 ? (
              <div className="module-form"><label>
                Customer (due goes to their khata)
                <select
                  value={customerId}
                  onChange={(event) => setCustomerId(event.target.value)}
                  required
                >
                  <option value="">Select customer</option>
                  {customers.map((customer) => (
                    <option key={customer.id} value={customer.id}>
                      {customer.name} · {customer.phone} · due{" "}
                      {formatPaise(customer.outstandingDuePaise)}
                    </option>
                  ))}
                </select>
              </label></div>
            ) : (
              <p className="empty-state">
                {customersHidden
                  ? "Udhaar billing needs a manager or owner login, because customer dues are not visible to staff."
                  : "Add a customer first from the Customers page, then bill on udhaar."}
              </p>
            ))}
          <button
            className="cta-link"
            type="submit"
            disabled={busy || cart.length === 0 || (method === "UDHAAR" && !customerId)}
          >
            {busy ? "Creating bill..." : "Create bill"}
          </button>
        </form>
      </article>

      <article className="panel glass">
        <div className="panel-head">
          <h2>Recent bills</h2>
        </div>
        {bills === null ? (
          <p className="empty-state">Loading bills...</p>
        ) : bills.length === 0 ? (
          <p className="empty-state">
            No bills to show yet. Your first bill will appear here.
          </p>
        ) : (
          <div className="order-list">
            {bills.slice(0, 10).map((bill) => (
              <article className="order-card" key={bill.id}>
                <div className="order-card-head">
                  <div>
                    <strong>Bill #{bill.billNumber}</strong>
                    <small>
                      {new Date(bill.createdAt).toLocaleString("en-IN")} ·{" "}
                      {bill.paymentMethod}
                    </small>
                  </div>
                  <strong>{formatPaise(bill.totalPaise)}</strong>
                </div>
                <ul className="order-lines">
                  {bill.lines.map((line) => (
                    <li key={line.sku}>
                      {line.productName} × {line.quantity} -{" "}
                      {formatPaise(line.lineTotalPaise)}
                    </li>
                  ))}
                </ul>
              </article>
            ))}
          </div>
        )}
      </article>
    </DashboardShell>
  );
}
