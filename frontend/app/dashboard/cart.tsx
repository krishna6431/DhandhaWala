"use client";

import { formatPaise, Product } from "../lib/api";

export type CartLine = { sku: string; quantity: number };

/**
 * Product picker shared by billing and order creation: tap to add,
 * quantity steppers, live total. Both flows send the same
 * {sku, quantity} items to the backend, which snapshots prices.
 */
export function CartPicker({
  products,
  cart,
  onChange,
}: {
  products: Product[];
  cart: CartLine[];
  onChange: (cart: CartLine[]) => void;
}) {
  const quantityOf = (sku: string) =>
    cart.find((line) => line.sku === sku)?.quantity ?? 0;

  function setQuantity(sku: string, quantity: number) {
    const rest = cart.filter((line) => line.sku !== sku);
    onChange(quantity > 0 ? [...rest, { sku, quantity }] : rest);
  }

  const totalPaise = cart.reduce((sum, line) => {
    const product = products.find((item) => item.sku === line.sku);
    return sum + (product ? product.pricePaise * line.quantity : 0);
  }, 0);

  if (products.length === 0) {
    return (
      <p className="empty-state">
        No products yet. Add your first product in Inventory, then come back.
      </p>
    );
  }

  return (
    <>
      <div className="order-list">
        {products.map((product) => {
          const quantity = quantityOf(product.sku);
          return (
            <article className="order-card" key={product.sku}>
              <div className="order-card-head">
                <div>
                  <strong>{product.name}</strong>
                  <small>
                    {product.sku} · {formatPaise(product.pricePaise)} ·{" "}
                    {product.stockQuantity} in stock
                  </small>
                </div>
                <div className="qty-stepper">
                  <button
                    type="button"
                    aria-label={`Remove one ${product.name}`}
                    disabled={quantity === 0}
                    onClick={() => setQuantity(product.sku, quantity - 1)}
                  >
                    −
                  </button>
                  <span>{quantity}</span>
                  <button
                    type="button"
                    aria-label={`Add one ${product.name}`}
                    onClick={() => setQuantity(product.sku, quantity + 1)}
                  >
                    +
                  </button>
                </div>
              </div>
            </article>
          );
        })}
      </div>
      <p className="cart-total">
        Total <strong>{formatPaise(totalPaise)}</strong>
      </p>
    </>
  );
}
