"use client";

import { FormEvent, useCallback, useEffect, useRef, useState } from "react";
import {
  adjustDue,
  createCustomer,
  Customer,
  DueEntry,
  fetchCustomers,
  fetchDueEntries,
  formatPaise,
  getSavedShop,
  rupeesToPaise,
  whatsappDueReminderUrl,
} from "../../lib/api";
import { CheckingLogin, DashboardShell, useSession } from "../shell";

export default function CustomersPage() {
  const user = useSession();
  const [customers, setCustomers] = useState<Customer[] | null>(null);
  const [onlyWithDues, setOnlyWithDues] = useState(false);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [form, setForm] = useState({ name: "", phone: "", openingDue: "" });
  const [openId, setOpenId] = useState("");
  const [entries, setEntries] = useState<DueEntry[]>([]);
  const [amount, setAmount] = useState("");
  const [note, setNote] = useState("");
  // One idempotency key per payment attempt, kept across retries so
  // a double-tap replays the ledger entry instead of paying twice.
  const paymentKey = useRef<string>(crypto.randomUUID());
  const shopName = getSavedShop()?.name ?? user?.shopSlug ?? "our shop";

  const load = useCallback(
    async (shopSlug: string) => {
      try {
        setCustomers(await fetchCustomers(shopSlug, onlyWithDues));
        setError("");
      } catch (err) {
        setError(
          err instanceof Error ? err.message : "Could not load customers.",
        );
      }
    },
    [onlyWithDues],
  );

  useEffect(() => {
    if (user) load(user.shopSlug);
  }, [user, load]);

  if (!user) return <CheckingLogin label="Customers" />;

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (!user) return;
    setBusy(true);
    setError("");
    try {
      await createCustomer(user.shopSlug, {
        name: form.name.trim(),
        phone: form.phone.trim(),
        openingDuePaise: form.openingDue ? rupeesToPaise(form.openingDue) : 0,
      });
      setForm({ name: "", phone: "", openingDue: "" });
      await load(user.shopSlug);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not add the customer.");
    } finally {
      setBusy(false);
    }
  }

  async function toggleLedger(customer: Customer) {
    if (!user) return;
    if (openId === customer.id) {
      setOpenId("");
      return;
    }
    setOpenId(customer.id);
    setAmount("");
    setNote("");
    try {
      setEntries(await fetchDueEntries(user.shopSlug, customer.id));
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not load the khata.");
    }
  }

  async function applyAdjustment(customer: Customer, kind: "dues" | "payments") {
    if (!user || !amount) return;
    setBusy(true);
    setError("");
    try {
      const entry = await adjustDue(
        user.shopSlug,
        customer.id,
        kind,
        rupeesToPaise(amount),
        note.trim() || undefined,
        kind === "payments" ? paymentKey.current : undefined,
      );
      if (kind === "payments") {
        paymentKey.current = crypto.randomUUID();
      }
      setEntries((current) => [
        ...current.filter((item) => item.id !== entry.id),
        entry,
      ]);
      setAmount("");
      setNote("");
      await load(user.shopSlug);
    } catch (err) {
      setError(err instanceof Error ? err.message : "That entry was refused.");
    } finally {
      setBusy(false);
    }
  }

  const totalDue = (customers ?? []).reduce(
    (sum, customer) => sum + customer.outstandingDuePaise,
    0,
  );

  return (
    <DashboardShell
      user={user}
      active="/dashboard/customers"
      title="Customers and udhaar"
      subtitle="Your digital khata - every due and payment is an entry, balance always auditable."
    >
      {error && <p className="form-error">{error}</p>}

      <article className="panel glass">
        <div className="panel-head">
          <h2>Add customer</h2>
          <span className="live-pill">Udhaar due {formatPaise(totalDue)}</span>
        </div>
        <form className="module-form" onSubmit={submit}>
          <label>
            Name
            <input
              required
              value={form.name}
              onChange={(e) => setForm({ ...form, name: e.target.value })}
              placeholder="Ramesh Gupta"
            />
          </label>
          <label>
            Phone
            <input
              required
              inputMode="tel"
              value={form.phone}
              onChange={(e) => setForm({ ...form, phone: e.target.value })}
              placeholder="9810012345"
            />
          </label>
          <label>
            Opening due (₹)
            <input
              inputMode="decimal"
              min="0"
              step="0.01"
              type="number"
              value={form.openingDue}
              onChange={(e) => setForm({ ...form, openingDue: e.target.value })}
              placeholder="0"
            />
          </label>
          <button className="cta-link" type="submit" disabled={busy}>
            {busy ? "Adding..." : "Add customer"}
          </button>
        </form>
      </article>

      <article className="panel glass">
        <div className="panel-head">
          <h2>Customers</h2>
          <button
            type="button"
            className={
              onlyWithDues ? "order-filter order-filter-active" : "order-filter"
            }
            onClick={() => setOnlyWithDues(!onlyWithDues)}
          >
            Only with dues
          </button>
        </div>
        {customers === null ? (
          <p className="empty-state">Loading customers...</p>
        ) : customers.length === 0 ? (
          <p className="empty-state">
            {onlyWithDues
              ? "Nobody owes you money right now. Khata clear."
              : "No customers yet. Add your first customer above."}
          </p>
        ) : (
          <div className="order-list">
            {customers.map((customer) => (
              <article className="order-card" key={customer.id}>
                <div className="order-card-head">
                  <div>
                    <strong>{customer.name}</strong>
                    <small>{customer.phone}</small>
                  </div>
                  <div className="order-actions">
                    <strong>
                      {customer.outstandingDuePaise > 0
                        ? `${formatPaise(customer.outstandingDuePaise)} due`
                        : "Settled"}
                    </strong>
                    {(() => {
                      const reminderUrl = whatsappDueReminderUrl(
                        customer,
                        shopName,
                      );
                      return reminderUrl ? (
                        <a
                          className="order-next"
                          href={reminderUrl}
                          target="_blank"
                          rel="noreferrer"
                        >
                          WhatsApp reminder
                        </a>
                      ) : null;
                    })()}
                    <button
                      type="button"
                      className="order-next"
                      onClick={() => toggleLedger(customer)}
                    >
                      {openId === customer.id ? "Close khata" : "Open khata"}
                    </button>
                  </div>
                </div>
                {openId === customer.id && (
                  <>
                    {entries.length === 0 ? (
                      <p className="empty-state">No entries yet.</p>
                    ) : (
                      <ul className="order-lines">
                        {entries.map((entry) => (
                          <li key={entry.id}>
                            {entry.type === "DUE" ? "Due added" : "Payment received"}{" "}
                            {formatPaise(entry.amountPaise)}
                            {entry.note ? ` · ${entry.note}` : ""} · balance{" "}
                            {formatPaise(entry.balanceAfterPaise)}
                          </li>
                        ))}
                      </ul>
                    )}
                    <div className="module-form">
                      <label>
                        Amount (₹)
                        <input
                          inputMode="decimal"
                          min="0.01"
                          step="0.01"
                          type="number"
                          value={amount}
                          onChange={(e) => setAmount(e.target.value)}
                          placeholder="200"
                        />
                      </label>
                      <label>
                        Note
                        <input
                          value={note}
                          onChange={(e) => setNote(e.target.value)}
                          placeholder="Atta + rice"
                        />
                      </label>
                      <div className="order-actions">
                        <button
                          type="button"
                          className="order-next"
                          disabled={busy || !amount}
                          onClick={() => applyAdjustment(customer, "dues")}
                        >
                          Add due
                        </button>
                        <button
                          type="button"
                          className="order-next"
                          disabled={busy || !amount}
                          onClick={() => applyAdjustment(customer, "payments")}
                        >
                          Record payment
                        </button>
                      </div>
                    </div>
                  </>
                )}
              </article>
            ))}
          </div>
        )}
      </article>
    </DashboardShell>
  );
}
