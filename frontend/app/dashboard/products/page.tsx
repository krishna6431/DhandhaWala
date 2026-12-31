"use client";

import { FormEvent, useCallback, useEffect, useState } from "react";
import {
  adjustStock,
  createProduct,
  fetchProducts,
  formatPaise,
  Product,
  rupeesToPaise,
} from "../../lib/api";
import { CheckingLogin, DashboardShell, useSession } from "../shell";

export default function ProductsPage() {
  const user = useSession();
  const [products, setProducts] = useState<Product[] | null>(null);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [form, setForm] = useState({
    name: "",
    sku: "",
    price: "",
    stock: "0",
    category: "",
  });

  const load = useCallback(async (shopSlug: string) => {
    try {
      setProducts(await fetchProducts(shopSlug));
      setError("");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not load products.");
    }
  }, []);

  useEffect(() => {
    if (user) load(user.shopSlug);
  }, [user, load]);

  if (!user) return <CheckingLogin label="Inventory" />;

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (!user) return;
    setBusy(true);
    setError("");
    try {
      const created = await createProduct(user.shopSlug, {
        name: form.name.trim(),
        sku: form.sku.trim(),
        pricePaise: rupeesToPaise(form.price),
        stockQuantity: Number(form.stock) || 0,
        category: form.category.trim() || undefined,
      });
      setProducts((current) => [...(current ?? []), created]);
      setForm({ name: "", sku: "", price: "", stock: "0", category: "" });
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not add the product.");
    } finally {
      setBusy(false);
    }
  }

  async function changeStock(product: Product, delta: number) {
    if (!user) return;
    setError("");
    try {
      const updated = await adjustStock(user.shopSlug, product.sku, delta);
      setProducts((current) =>
        (current ?? []).map((item) => (item.sku === updated.sku ? updated : item)),
      );
    } catch (err) {
      setError(err instanceof Error ? err.message : "Stock change was refused.");
    }
  }

  const lowStock = (products ?? []).filter((product) => product.stockQuantity <= 5);

  return (
    <DashboardShell
      user={user}
      active="/dashboard/products"
      title="Inventory"
      subtitle="Catalog, prices and stock counts for your shop."
    >
      {error && <p className="form-error">{error}</p>}

      <article className="panel glass">
        <div className="panel-head">
          <h2>Add product</h2>
          <span className="live-pill">{products?.length ?? 0} products</span>
        </div>
        <form className="module-form" onSubmit={submit}>
          <label>
            Product name
            <input
              required
              value={form.name}
              onChange={(e) => setForm({ ...form, name: e.target.value })}
              placeholder="Atta 10kg"
            />
          </label>
          <label>
            SKU
            <input
              required
              value={form.sku}
              onChange={(e) => setForm({ ...form, sku: e.target.value })}
              placeholder="ATTA10"
            />
          </label>
          <label>
            Price (₹)
            <input
              required
              inputMode="decimal"
              min="0.01"
              step="0.01"
              type="number"
              value={form.price}
              onChange={(e) => setForm({ ...form, price: e.target.value })}
              placeholder="499"
            />
          </label>
          <label>
            Stock
            <input
              inputMode="numeric"
              min="0"
              type="number"
              value={form.stock}
              onChange={(e) => setForm({ ...form, stock: e.target.value })}
            />
          </label>
          <label>
            Category
            <input
              value={form.category}
              onChange={(e) => setForm({ ...form, category: e.target.value })}
              placeholder="Grocery"
            />
          </label>
          <button className="cta-link" type="submit" disabled={busy}>
            {busy ? "Adding..." : "Add product"}
          </button>
        </form>
      </article>

      <article className="panel glass">
        <div className="panel-head">
          <h2>Products</h2>
          {lowStock.length > 0 && (
            <span className="live-pill">{lowStock.length} low on stock</span>
          )}
        </div>
        {products === null ? (
          <p className="empty-state">Loading products...</p>
        ) : products.length === 0 ? (
          <p className="empty-state">
            No products yet. Add your first product above - it will show on
            your storefront and in billing.
          </p>
        ) : (
          <div className="order-list">
            {products.map((product) => (
              <article className="order-card" key={product.sku}>
                <div className="order-card-head">
                  <div>
                    <strong>{product.name}</strong>
                    <small>
                      {product.sku}
                      {product.category ? ` · ${product.category}` : ""} ·{" "}
                      {formatPaise(product.pricePaise)}
                    </small>
                  </div>
                  <div className="qty-stepper">
                    <button
                      type="button"
                      aria-label={`Reduce stock of ${product.name}`}
                      disabled={product.stockQuantity === 0}
                      onClick={() => changeStock(product, -1)}
                    >
                      −
                    </button>
                    <span>{product.stockQuantity} in stock</span>
                    <button
                      type="button"
                      aria-label={`Increase stock of ${product.name}`}
                      onClick={() => changeStock(product, 1)}
                    >
                      +
                    </button>
                  </div>
                </div>
                {product.stockQuantity <= 5 && (
                  <p className="low-stock-note">
                    {product.stockQuantity === 0
                      ? "Out of stock - customers see it as unavailable."
                      : "Low stock - time to reorder."}
                  </p>
                )}
              </article>
            ))}
          </div>
        )}
      </article>
    </DashboardShell>
  );
}
