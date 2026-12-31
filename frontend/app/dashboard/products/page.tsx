"use client";

import { FormEvent, useCallback, useEffect, useState } from "react";
import {
  adjustStock,
  createProduct,
  fetchProducts,
  fetchSmartListing,
  formatPaise,
  Product,
  rupeesToPaise,
  updateProductDetails,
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
    description: "",
    unitLabel: "",
    imageUrl: "",
    mrp: "",
  });
  const [listingNote, setListingNote] = useState("");
  const [listingBusy, setListingBusy] = useState(false);
  const [editingSku, setEditingSku] = useState("");
  const [details, setDetails] = useState({
    category: "",
    description: "",
    unitLabel: "",
    imageUrl: "",
    mrp: "",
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
        description: form.description.trim() || undefined,
        unitLabel: form.unitLabel.trim() || undefined,
        imageUrl: form.imageUrl.trim() || undefined,
        mrpPaise: form.mrp ? rupeesToPaise(form.mrp) : undefined,
      });
      setProducts((current) => [...(current ?? []), created]);
      setForm({
        name: "", sku: "", price: "", stock: "0", category: "",
        description: "", unitLabel: "", imageUrl: "", mrp: "",
      });
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not add the product.");
    } finally {
      setBusy(false);
    }
  }

  /**
   * Fills the store-page fields from the product name. The
   * suggestion is editable text only - saving still happens through
   * Add product, and the note names which generator answered.
   */
  async function applySmartListing() {
    if (!user || !form.name.trim()) return;
    setListingBusy(true);
    setError("");
    try {
      const suggestion = await fetchSmartListing(user.shopSlug, {
        name: form.name.trim(),
        pricePaise: form.price ? rupeesToPaise(form.price) : undefined,
        unitLabel: form.unitLabel.trim() || undefined,
        category: form.category.trim() || undefined,
      });
      setForm((current) => ({
        ...current,
        category: suggestion.category,
        description: suggestion.description,
        unitLabel: suggestion.unitLabel,
      }));
      setListingNote(
        `Smart listing applied (${suggestion.provider}) - ` +
          `${suggestion.offerText} Tags: ${suggestion.tags.join(", ")}. ` +
          "Edit anything before saving.",
      );
    } catch (err) {
      setError(
        err instanceof Error ? err.message : "Smart listing is unavailable.",
      );
    } finally {
      setListingBusy(false);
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

  function startEditing(product: Product) {
    setEditingSku(product.sku);
    setDetails({
      category: product.category ?? "",
      description: product.description ?? "",
      unitLabel: product.unitLabel ?? "",
      imageUrl: product.imageUrl ?? "",
      mrp: product.mrpPaise ? String(product.mrpPaise / 100) : "",
    });
  }

  async function saveDetails(product: Product) {
    if (!user) return;
    setError("");
    try {
      const updated = await updateProductDetails(user.shopSlug, product.sku, {
        category: details.category.trim() || undefined,
        description: details.description.trim() || undefined,
        unitLabel: details.unitLabel.trim() || undefined,
        imageUrl: details.imageUrl.trim() || undefined,
        mrpPaise: details.mrp ? rupeesToPaise(details.mrp) : undefined,
      });
      setProducts((current) =>
        (current ?? []).map((item) => (item.sku === updated.sku ? updated : item)),
      );
      setEditingSku("");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Details could not be saved.");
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
          <label>
            Pack size (store page)
            <input
              value={form.unitLabel}
              onChange={(e) => setForm({ ...form, unitLabel: e.target.value })}
              placeholder="10 kg"
            />
          </label>
          <label>
            MRP (₹, for offer badge)
            <input
              inputMode="decimal"
              min="0"
              step="0.01"
              type="number"
              value={form.mrp}
              onChange={(e) => setForm({ ...form, mrp: e.target.value })}
              placeholder="549"
            />
          </label>
          <label>
            Photo URL (https)
            <input
              value={form.imageUrl}
              onChange={(e) => setForm({ ...form, imageUrl: e.target.value })}
              placeholder="https://.../atta.jpg"
            />
          </label>
          <label>
            Description (store page)
            <input
              value={form.description}
              onChange={(e) => setForm({ ...form, description: e.target.value })}
              placeholder="Chakki fresh whole wheat atta"
            />
          </label>
          <button
            type="button"
            className="order-filter"
            disabled={listingBusy || !form.name.trim()}
            onClick={applySmartListing}
          >
            {listingBusy ? "Writing listing..." : "Smart listing from name"}
          </button>
          {listingNote && <p className="empty-state">{listingNote}</p>}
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
                      {product.mrpPaise && product.mrpPaise > product.pricePaise
                        ? ` · MRP ${formatPaise(product.mrpPaise)} (${product.discountPercent}% off)`
                        : ""}
                      {product.imageUrl ? " · 📷 photo on store page" : ""}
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
                {editingSku === product.sku ? (
                  <div className="module-form">
                    <label>
                      Category
                      <input value={details.category}
                        onChange={(e) => setDetails({ ...details, category: e.target.value })} />
                    </label>
                    <label>
                      Pack size
                      <input value={details.unitLabel} placeholder="10 kg"
                        onChange={(e) => setDetails({ ...details, unitLabel: e.target.value })} />
                    </label>
                    <label>
                      MRP (₹)
                      <input type="number" min="0" step="0.01" value={details.mrp}
                        onChange={(e) => setDetails({ ...details, mrp: e.target.value })} />
                    </label>
                    <label>
                      Photo URL (https)
                      <input value={details.imageUrl} placeholder="https://.../photo.jpg"
                        onChange={(e) => setDetails({ ...details, imageUrl: e.target.value })} />
                    </label>
                    <label>
                      Description
                      <input value={details.description}
                        onChange={(e) => setDetails({ ...details, description: e.target.value })} />
                    </label>
                    <button type="button" className="cta-link" onClick={() => saveDetails(product)}>
                      Save store details
                    </button>
                    <button type="button" className="order-cancel" onClick={() => setEditingSku("")}>
                      Cancel
                    </button>
                  </div>
                ) : (
                  <button type="button" className="order-filter" onClick={() => startEditing(product)}>
                    Edit store photo / offer
                  </button>
                )}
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
