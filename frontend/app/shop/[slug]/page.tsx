"use client";

import Link from "next/link";
import { FormEvent, use, useEffect, useMemo, useRef, useState } from "react";
import {
  checkoutStorefront,
  CheckoutResult,
  fetchStorefront,
  formatPaise,
  PaymentMethod,
  Storefront,
  StorefrontProduct,
} from "../../lib/api";

/**
 * The customer store page - Blinkit-style catalog, cart and checkout
 * for one shop, no login. The backend owns prices, offers, delivery
 * fee and order rules; this page is a thin cart over that API. Cart
 * lives in localStorage per shop so a refresh does not lose it, and
 * checkout sends one idempotency key per attempt so a double-tap on
 * Place order replays the same order instead of duplicating it.
 */

type Cart = Record<string, number>;

const PAYMENT_OPTIONS: { value: PaymentMethod; label: string; hint: string }[] = [
  { value: "UPI", label: "Pay by UPI", hint: "Pay now with any UPI app" },
  { value: "CASH", label: "Cash on delivery", hint: "Pay when your order arrives" },
  { value: "UDHAAR", label: "Udhaar (khata)", hint: "Shop adds it to your khata, pay later" },
];

function productEmoji(product: StorefrontProduct): string {
  const text = `${product.name} ${product.category ?? ""}`.toLowerCase();
  if (/milk|dairy|curd|paneer|cheese|butter/.test(text)) return "🥛";
  if (/atta|flour|rice|dal|grain|wheat/.test(text)) return "🌾";
  if (/biscuit|snack|chips|namkeen|chocolate/.test(text)) return "🍪";
  if (/sugar|salt|masala|spice|tea|coffee/.test(text)) return "🧂";
  if (/soap|shampoo|detergent|clean/.test(text)) return "🧼";
  if (/fruit|apple|banana|mango/.test(text)) return "🍎";
  if (/vegetable|onion|potato|tomato/.test(text)) return "🥦";
  return "🛒";
}

export default function StorefrontPage({
  params,
}: {
  params: Promise<{ slug: string }>;
}) {
  const { slug } = use(params);
  const [storefront, setStorefront] = useState<Storefront | null>(null);
  const [error, setError] = useState("");
  const [search, setSearch] = useState("");
  const [category, setCategory] = useState("All");
  const [cart, setCart] = useState<Cart>({});
  const [detail, setDetail] = useState<StorefrontProduct | null>(null);
  const [cartOpen, setCartOpen] = useState(false);
  const [placing, setPlacing] = useState(false);
  const [checkoutError, setCheckoutError] = useState("");
  const [placed, setPlaced] = useState<CheckoutResult | null>(null);
  const [form, setForm] = useState({
    name: "",
    phone: "",
    address: "",
    note: "",
    payment: "UPI" as PaymentMethod,
  });
  const idempotencyKey = useRef<string>(crypto.randomUUID());
  const cartStorageKey = `dhandhawala-cart-${slug}`;

  useEffect(() => {
    fetchStorefront(slug)
      .then(setStorefront)
      .catch((err) =>
        setError(err instanceof Error ? err.message : "This shop could not be found."),
      );
    try {
      const saved = localStorage.getItem(cartStorageKey);
      if (saved) setCart(JSON.parse(saved) as Cart);
    } catch {
      // A corrupt saved cart just starts empty.
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [slug]);

  useEffect(() => {
    try {
      localStorage.setItem(cartStorageKey, JSON.stringify(cart));
    } catch {
      // Private mode: cart still works for this visit.
    }
  }, [cart, cartStorageKey]);

  const categories = useMemo(() => {
    const names = new Set<string>();
    storefront?.products.forEach((p) => names.add(p.category ?? "General"));
    return ["All", ...[...names].sort()];
  }, [storefront]);

  const visible = useMemo(() => {
    const query = search.trim().toLowerCase();
    return (storefront?.products ?? []).filter((product) => {
      const inCategory =
        category === "All" || (product.category ?? "General") === category;
      const matches =
        !query ||
        `${product.name} ${product.category ?? ""} ${product.description ?? ""}`
          .toLowerCase()
          .includes(query);
      return inCategory && matches;
    });
  }, [storefront, search, category]);

  const cartLines = useMemo(() => {
    const bySku = new Map((storefront?.products ?? []).map((p) => [p.sku, p]));
    return Object.entries(cart)
      .filter(([, qty]) => qty > 0)
      .map(([sku, qty]) => ({ product: bySku.get(sku), qty }))
      .filter((line): line is { product: StorefrontProduct; qty: number } =>
        Boolean(line.product),
      );
  }, [cart, storefront]);

  const itemCount = cartLines.reduce((sum, line) => sum + line.qty, 0);
  const subtotal = cartLines.reduce(
    (sum, line) => sum + line.product.pricePaise * line.qty,
    0,
  );
  const mrpTotal = cartLines.reduce(
    (sum, line) =>
      sum + (line.product.mrpPaise ?? line.product.pricePaise) * line.qty,
    0,
  );
  const savings = Math.max(0, mrpTotal - subtotal);
  const deliveryFee =
    !storefront || subtotal === 0 || subtotal >= storefront.freeDeliveryAbovePaise
      ? 0
      : storefront.deliveryFeePaise;
  const grandTotal = subtotal + deliveryFee;
  const awayFromFreeDelivery = storefront
    ? Math.max(0, storefront.freeDeliveryAbovePaise - subtotal)
    : 0;

  function setQty(sku: string, qty: number) {
    setCart((current) => {
      const next = { ...current };
      if (qty <= 0) delete next[sku];
      else next[sku] = Math.min(qty, 99);
      return next;
    });
  }

  async function placeOrder(event: FormEvent) {
    event.preventDefault();
    if (cartLines.length === 0) return;
    setPlacing(true);
    setCheckoutError("");
    try {
      const result = await checkoutStorefront(
        slug,
        {
          customerName: form.name.trim(),
          customerPhone: form.phone.trim(),
          items: cartLines.map((line) => ({
            sku: line.product.sku,
            quantity: line.qty,
          })),
          paymentMethod: form.payment,
          deliveryAddress: form.address.trim() || undefined,
          note: form.note.trim() || undefined,
        },
        idempotencyKey.current,
      );
      idempotencyKey.current = crypto.randomUUID();
      setPlaced(result);
      setCart({});
      setCartOpen(false);
    } catch (err) {
      setCheckoutError(
        err instanceof Error
          ? err.message
          : "Could not place the order. Retrying is safe - it will not duplicate.",
      );
    } finally {
      setPlacing(false);
    }
  }

  if (error) {
    return (
      <main className="store-page">
        <section className="store-empty">
          <h1>Shop not found</h1>
          <p>{error}</p>
          <Link href="/">Go to DhandhaWala</Link>
        </section>
      </main>
    );
  }

  if (!storefront) {
    return (
      <main className="store-page">
        <section className="store-empty">
          <h1>Loading shop...</h1>
          <p>Fetching fresh prices and offers.</p>
        </section>
      </main>
    );
  }

  const { shop } = storefront;
  const bestOffer = Math.max(0, ...storefront.products.map((p) => p.discountPercent));

  return (
    <main className="store-page">
      <header className="store-header">
        <div className="store-header-inner">
          <div className="store-brand-row">
            <div>
              <p className="store-delivery-line">⚡ Delivery from your neighbourhood shop</p>
              <h1>{shop.name}</h1>
              <p className="store-shop-meta">
                {shop.type} · {shop.city} · by {shop.ownerName}
              </p>
            </div>
            <button
              type="button"
              className="store-cart-button"
              onClick={() => setCartOpen(true)}
            >
              🛒 My Cart
              {itemCount > 0 && <span>{itemCount}</span>}
            </button>
          </div>
          <label className="store-search">
            <span aria-hidden="true">🔍</span>
            <input
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder={`Search in ${shop.name} - atta, milk, biscuits...`}
              aria-label="Search products"
            />
          </label>
        </div>
      </header>

      <div className="store-body">
        <section className="store-offer-banner">
          <strong>
            {bestOffer > 0
              ? `Up to ${bestOffer}% OFF on MRP today`
              : "Fresh stock, honest prices"}
          </strong>
          <span>
            FREE delivery above {formatPaise(storefront.freeDeliveryAbovePaise)} ·
            Pay by UPI, cash or udhaar khata
          </span>
        </section>

        <nav className="store-categories" aria-label="Categories">
          {categories.map((name) => (
            <button
              key={name}
              type="button"
              className={category === name ? "store-category-active" : ""}
              onClick={() => setCategory(name)}
            >
              {name}
            </button>
          ))}
        </nav>

        {placed && (
          <section className="store-success" role="status">
            <h2>✅ Order #{placed.order.orderNumber} placed</h2>
            <p>
              {formatPaise(placed.order.totalPaise)} · {placed.order.paymentMethod} ·{" "}
              {placed.paymentInstruction}
            </p>
            <p className="store-success-note">
              The shop will confirm your order shortly. Keep your phone handy -
              they may call {placed.order.customerPhone}.
            </p>
            {placed.upiPayUrl && (
              <a className="store-pay-button" href={placed.upiPayUrl}>
                Pay {formatPaise(placed.order.totalPaise)} with UPI app
              </a>
            )}
            <button type="button" className="store-link-button" onClick={() => setPlaced(null)}>
              Continue shopping
            </button>
          </section>
        )}

        <h2 className="store-section-title">
          {category === "All" ? "All products" : category}
          <span>{visible.length} items</span>
        </h2>

        {visible.length === 0 ? (
          <p className="store-no-results">
            Nothing matches. Try another search or category.
          </p>
        ) : (
          <section className="store-grid">
            {visible.map((product) => {
              const qty = cart[product.sku] ?? 0;
              return (
                <article className="store-card" key={product.sku}>
                  <button
                    type="button"
                    className="store-card-media"
                    onClick={() => setDetail(product)}
                    aria-label={`View ${product.name} details`}
                  >
                    {product.discountPercent > 0 && (
                      <span className="store-offer-badge">
                        {product.discountPercent}% OFF
                      </span>
                    )}
                    {product.imageUrl ? (
                      // Shopkeeper-provided photo URL; plain img keeps any host working.
                      // eslint-disable-next-line @next/next/no-img-element
                      <img src={product.imageUrl} alt={product.name} loading="lazy" />
                    ) : (
                      <span className="store-card-emoji" aria-hidden="true">
                        {productEmoji(product)}
                      </span>
                    )}
                    {!product.inStock && (
                      <span className="store-out-badge">Out of stock</span>
                    )}
                  </button>
                  <div className="store-card-body">
                    <p className="store-card-unit">
                      {product.unitLabel ?? product.category ?? "1 pack"}
                    </p>
                    <h3>{product.name}</h3>
                    {product.description && (
                      <p className="store-card-desc">{product.description}</p>
                    )}
                    <div className="store-card-foot">
                      <p className="store-price">
                        <strong>{formatPaise(product.pricePaise)}</strong>
                        {product.mrpPaise && product.mrpPaise > product.pricePaise && (
                          <s>{formatPaise(product.mrpPaise)}</s>
                        )}
                      </p>
                      {!product.inStock ? (
                        <button type="button" className="store-add" disabled>
                          ADD
                        </button>
                      ) : qty === 0 ? (
                        <button
                          type="button"
                          className="store-add"
                          onClick={() => setQty(product.sku, 1)}
                        >
                          ADD
                        </button>
                      ) : (
                        <div className="store-stepper" aria-label={`Quantity of ${product.name}`}>
                          <button type="button" onClick={() => setQty(product.sku, qty - 1)}>
                            −
                          </button>
                          <span>{qty}</span>
                          <button type="button" onClick={() => setQty(product.sku, qty + 1)}>
                            +
                          </button>
                        </div>
                      )}
                    </div>
                  </div>
                </article>
              );
            })}
          </section>
        )}

        <footer className="store-footer">
          <p>
            {shop.name}, {shop.city} · Prices include all taxes where applicable ·
            Powered by <Link href="/">DhandhaWala</Link>
          </p>
        </footer>
      </div>

      {itemCount > 0 && !cartOpen && (
        <button type="button" className="store-cart-bar" onClick={() => setCartOpen(true)}>
          <span>
            {itemCount} item{itemCount === 1 ? "" : "s"} · {formatPaise(subtotal)}
            {savings > 0 && <small>You save {formatPaise(savings)}</small>}
          </span>
          <strong>View cart →</strong>
        </button>
      )}

      {detail && (
        <div className="store-sheet-backdrop" role="presentation" onClick={() => setDetail(null)}>
          <section
            className="store-sheet"
            role="dialog"
            aria-label={`${detail.name} details`}
            onClick={(e) => e.stopPropagation()}
          >
            <button type="button" className="store-sheet-close" onClick={() => setDetail(null)}>
              ✕
            </button>
            <div className="store-detail-media">
              {detail.discountPercent > 0 && (
                <span className="store-offer-badge">{detail.discountPercent}% OFF</span>
              )}
              {detail.imageUrl ? (
                // eslint-disable-next-line @next/next/no-img-element
                <img src={detail.imageUrl} alt={detail.name} />
              ) : (
                <span className="store-card-emoji" aria-hidden="true">
                  {productEmoji(detail)}
                </span>
              )}
            </div>
            <p className="store-card-unit">
              {detail.unitLabel ?? detail.category ?? "1 pack"}
            </p>
            <h2>{detail.name}</h2>
            <p className="store-price store-price-large">
              <strong>{formatPaise(detail.pricePaise)}</strong>
              {detail.mrpPaise && detail.mrpPaise > detail.pricePaise && (
                <>
                  <s>{formatPaise(detail.mrpPaise)}</s>
                  <span className="store-save-line">
                    Save {formatPaise(detail.mrpPaise - detail.pricePaise)}
                  </span>
                </>
              )}
            </p>
            <p className="store-detail-desc">
              {detail.description ??
                `Quality ${detail.name} from ${shop.name}, packed fresh for your home.`}
            </p>
            <ul className="store-detail-points">
              <li>{detail.inStock ? "✅ In stock at the shop" : "❌ Out of stock right now"}</li>
              <li>🚲 Delivery by the shop in {shop.city}</li>
              <li>💳 Pay by UPI, cash on delivery or udhaar khata</li>
            </ul>
            {detail.inStock &&
              ((cart[detail.sku] ?? 0) === 0 ? (
                <button
                  type="button"
                  className="store-add store-add-wide"
                  onClick={() => setQty(detail.sku, 1)}
                >
                  ADD TO CART
                </button>
              ) : (
                <div className="store-stepper store-stepper-wide">
                  <button type="button" onClick={() => setQty(detail.sku, (cart[detail.sku] ?? 0) - 1)}>
                    −
                  </button>
                  <span>{cart[detail.sku]} in cart</span>
                  <button type="button" onClick={() => setQty(detail.sku, (cart[detail.sku] ?? 0) + 1)}>
                    +
                  </button>
                </div>
              ))}
          </section>
        </div>
      )}

      {cartOpen && (
        <div className="store-sheet-backdrop" role="presentation" onClick={() => setCartOpen(false)}>
          <section
            className="store-sheet store-cart-sheet"
            role="dialog"
            aria-label="Your cart and checkout"
            onClick={(e) => e.stopPropagation()}
          >
            <button type="button" className="store-sheet-close" onClick={() => setCartOpen(false)}>
              ✕
            </button>
            <h2>Your cart</h2>
            {cartLines.length === 0 ? (
              <p className="store-no-results">Your cart is empty. Add something tasty.</p>
            ) : (
              <form onSubmit={placeOrder}>
                <ul className="store-cart-lines">
                  {cartLines.map(({ product, qty }) => (
                    <li key={product.sku}>
                      <span className="store-cart-thumb" aria-hidden="true">
                        {product.imageUrl ? (
                          // eslint-disable-next-line @next/next/no-img-element
                          <img src={product.imageUrl} alt="" />
                        ) : (
                          productEmoji(product)
                        )}
                      </span>
                      <span className="store-cart-line-name">
                        <strong>{product.name}</strong>
                        <small>
                          {product.unitLabel ?? ""} · {formatPaise(product.pricePaise)}
                          {product.mrpPaise && product.mrpPaise > product.pricePaise && (
                            <s> {formatPaise(product.mrpPaise)}</s>
                          )}
                        </small>
                      </span>
                      <span className="store-stepper">
                        <button type="button" onClick={() => setQty(product.sku, qty - 1)}>
                          −
                        </button>
                        <span>{qty}</span>
                        <button type="button" onClick={() => setQty(product.sku, qty + 1)}>
                          +
                        </button>
                      </span>
                      <strong>{formatPaise(product.pricePaise * qty)}</strong>
                    </li>
                  ))}
                </ul>

                {awayFromFreeDelivery > 0 ? (
                  <p className="store-free-delivery">
                    Add {formatPaise(awayFromFreeDelivery)} more for FREE delivery
                  </p>
                ) : (
                  <p className="store-free-delivery store-free-delivery-on">
                    🎉 You unlocked FREE delivery
                  </p>
                )}

                <div className="store-bill">
                  <h3>Bill details</h3>
                  <p>
                    <span>Item total</span>
                    <span>
                      {savings > 0 && <s>{formatPaise(mrpTotal)}</s>}{" "}
                      {formatPaise(subtotal)}
                    </span>
                  </p>
                  <p>
                    <span>Delivery charge</span>
                    <span>{deliveryFee === 0 ? "FREE" : formatPaise(deliveryFee)}</span>
                  </p>
                  {savings > 0 && (
                    <p className="store-bill-save">
                      <span>Your savings</span>
                      <span>{formatPaise(savings)}</span>
                    </p>
                  )}
                  <p className="store-bill-total">
                    <span>To pay</span>
                    <span>{formatPaise(grandTotal)}</span>
                  </p>
                </div>

                <div className="store-checkout-fields">
                  <label>
                    Your name
                    <input
                      required
                      value={form.name}
                      onChange={(e) => setForm({ ...form, name: e.target.value })}
                      placeholder="Priya Sharma"
                    />
                  </label>
                  <label>
                    Mobile number
                    <input
                      required
                      inputMode="tel"
                      value={form.phone}
                      onChange={(e) => setForm({ ...form, phone: e.target.value })}
                      placeholder="9810012345"
                    />
                  </label>
                  <label>
                    Delivery address
                    <textarea
                      required
                      value={form.address}
                      onChange={(e) => setForm({ ...form, address: e.target.value })}
                      placeholder="House, street, landmark"
                      rows={2}
                    />
                  </label>
                  <label>
                    Note for the shop (optional)
                    <input
                      value={form.note}
                      onChange={(e) => setForm({ ...form, note: e.target.value })}
                      placeholder="Ring the bell, less spicy..."
                    />
                  </label>
                </div>

                <fieldset className="store-payment">
                  <legend>Pay using</legend>
                  {PAYMENT_OPTIONS.map((option) => (
                    <label
                      key={option.value}
                      className={form.payment === option.value ? "store-payment-on" : ""}
                    >
                      <input
                        type="radio"
                        name="payment"
                        value={option.value}
                        checked={form.payment === option.value}
                        onChange={() => setForm({ ...form, payment: option.value })}
                      />
                      <span>
                        <strong>{option.label}</strong>
                        <small>
                          {option.value === "UPI" && !storefront.upiId
                            ? "Shop will share UPI details after ordering"
                            : option.hint}
                        </small>
                      </span>
                    </label>
                  ))}
                </fieldset>

                {checkoutError && (
                  <p className="store-checkout-error" role="alert">
                    {checkoutError}
                  </p>
                )}

                <button type="submit" className="store-place-order" disabled={placing}>
                  {placing
                    ? "Placing order..."
                    : `Place order · ${formatPaise(grandTotal)}`}
                </button>
                <p className="store-checkout-note">
                  {form.payment === "UPI"
                    ? "After placing, pay with any UPI app. The shop confirms once payment is seen."
                    : form.payment === "UDHAAR"
                      ? "The shop adds this to your khata after confirming."
                      : "Pay in cash when your order arrives."}
                </p>
              </form>
            )}
          </section>
        </div>
      )}
    </main>
  );
}
