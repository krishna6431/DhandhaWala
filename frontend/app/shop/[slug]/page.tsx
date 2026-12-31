"use client";

import Link from "next/link";
import { use, useEffect, useState } from "react";
import { fetchStorefront, formatPaise, Storefront } from "../../lib/api";

export default function StorefrontPage({
  params,
}: {
  params: Promise<{ slug: string }>;
}) {
  const { slug } = use(params);
  const [storefront, setStorefront] = useState<Storefront | null>(null);
  const [error, setError] = useState("");

  useEffect(() => {
    fetchStorefront(slug)
      .then(setStorefront)
      .catch((err) =>
        setError(
          err instanceof Error ? err.message : "This shop could not be found.",
        ),
      );
  }, [slug]);

  return (
    <main>
      <nav className="topnav glass">
        <Link className="brand" href="/">
          <span className="brand-mark" aria-hidden="true">
            D
          </span>
          DhandhaWala
        </Link>
        <div className="topnav-links">
          <Link href="/onboarding">Set up your shop</Link>
        </div>
      </nav>

      {error ? (
        <section className="success-card glass">
          <p className="eyebrow">Storefront</p>
          <h1>Shop not found</h1>
          <p className="subtext">{error}</p>
        </section>
      ) : !storefront ? (
        <section className="success-card glass">
          <p className="eyebrow">Storefront</p>
          <h1>Loading shop...</h1>
        </section>
      ) : (
        <>
          <p className="eyebrow">
            {storefront.shop.type} · {storefront.shop.city}
          </p>
          <h1>
            {storefront.shop.name}
            <span className="gradient-text">.</span>
          </h1>
          <p className="subtext">
            Catalog and prices from {storefront.shop.ownerName}. Message the
            shop to order - pay by UPI or cash on pickup.
          </p>

          <article className="panel glass">
            <div className="panel-head">
              <h2>Products</h2>
              <span className="live-pill">
                {storefront.products.length} items
              </span>
            </div>
            {storefront.products.length === 0 ? (
              <p className="empty-state">
                This shop has not added products yet. Check back soon.
              </p>
            ) : (
              <div className="order-list">
                {storefront.products.map((product) => (
                  <article className="order-card" key={product.sku}>
                    <div className="order-card-head">
                      <div>
                        <strong>{product.name}</strong>
                        <small>
                          {product.category ?? "General"} ·{" "}
                          {product.inStock ? "In stock" : "Out of stock"}
                        </small>
                      </div>
                      <strong>{formatPaise(product.pricePaise)}</strong>
                    </div>
                  </article>
                ))}
              </div>
            )}
          </article>
        </>
      )}
    </main>
  );
}
