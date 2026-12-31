"use client";

import { FormEvent, useState } from "react";
import { createStaff } from "../../lib/api";
import { CheckingLogin, DashboardShell, useSession } from "../shell";

export default function StaffPage() {
  const user = useSession();
  const [form, setForm] = useState({
    email: "",
    password: "",
    role: "STAFF" as "MANAGER" | "STAFF",
  });
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [busy, setBusy] = useState(false);

  if (!user) return <CheckingLogin label="Staff" />;

  async function submit(event: FormEvent) {
    event.preventDefault();
    setBusy(true);
    setError("");
    setNotice("");
    try {
      const staff = await createStaff(form);
      setNotice(
        `${staff.email} added as ${staff.role}. They can log in with this email and password.`,
      );
      setForm({ email: "", password: "", role: "STAFF" });
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not add staff.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <DashboardShell
      user={user}
      active="/dashboard/staff"
      title="Staff"
      subtitle="Staff bill and fulfil orders. Managers also run inventory, customers and reports. Only the owner adds people."
    >
      {error && <p className="form-error">{error}</p>}
      {notice && <p className="form-success">{notice}</p>}
      <article className="panel glass">
        <div className="panel-head">
          <h2>Add staff or manager</h2>
        </div>
        {user.role !== "OWNER" ? (
          <p className="empty-state">
            You are signed in as {user.role}. Only the shop owner can add
            staff or managers.
          </p>
        ) : (
          <form className="module-form" onSubmit={submit}>
            <label>
              Email
              <input
                required
                type="email"
                value={form.email}
                onChange={(e) => setForm({ ...form, email: e.target.value })}
                placeholder="staff@example.com"
              />
            </label>
            <label>
              Password
              <input
                required
                minLength={8}
                type="password"
                value={form.password}
                onChange={(e) => setForm({ ...form, password: e.target.value })}
                placeholder="At least 8 characters"
              />
            </label>
            <label>
              Role
              <select
                value={form.role}
                onChange={(e) =>
                  setForm({ ...form, role: e.target.value as "MANAGER" | "STAFF" })
                }
              >
                <option value="STAFF">Staff - billing and orders</option>
                <option value="MANAGER">
                  Manager - inventory, customers, reports
                </option>
              </select>
            </label>
            <button className="cta-link" type="submit" disabled={busy}>
              {busy ? "Adding..." : "Add person"}
            </button>
          </form>
        )}
      </article>
    </DashboardShell>
  );
}
