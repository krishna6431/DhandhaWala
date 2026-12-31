export const API_BASE =
  process.env.NEXT_PUBLIC_API_URL ?? "https://dhandhawala-backend.onrender.com";

export type SessionUser = {
  id: string;
  email: string;
  shopSlug: string;
  role: string;
};

const TOKEN_KEY = "dhandhawala-token";
const USER_KEY = "dhandhawala-user";
const SHOP_KEY = "dhandhawala-shop";

export function saveSession(token: string, user: SessionUser) {
  localStorage.setItem(TOKEN_KEY, token);
  localStorage.setItem(USER_KEY, JSON.stringify(user));
}

export function getToken(): string | null {
  return typeof window === "undefined" ? null : localStorage.getItem(TOKEN_KEY);
}

export function getSavedUser(): SessionUser | null {
  try {
    const raw = localStorage.getItem(USER_KEY);
    return raw ? (JSON.parse(raw) as SessionUser) : null;
  } catch {
    return null;
  }
}

export function saveShop(shop: unknown) {
  localStorage.setItem(SHOP_KEY, JSON.stringify(shop));
}

export function getSavedShop(): { name?: string; slug?: string } | null {
  try {
    const raw = localStorage.getItem(SHOP_KEY);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

export function clearSession() {
  localStorage.removeItem(TOKEN_KEY);
  localStorage.removeItem(USER_KEY);
  localStorage.removeItem(SHOP_KEY);
}

export class ApiError extends Error {
  status: number;
  constructor(status: number, message: string) {
    super(message);
    this.status = status;
  }
}

export async function apiFetch<T>(path: string, init: RequestInit = {}): Promise<T> {
  let response: Response;
  // Shop endpoints require the session token; attach it here once so
  // every call is authenticated instead of each page remembering.
  const token = getToken();
  try {
    response = await fetch(`${API_BASE}${path}`, {
      ...init,
      headers: {
        "Content-Type": "application/json",
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
        ...(init.headers ?? {}),
      },
    });
  } catch {
    throw new ApiError(0, "Cannot reach the server. It may be waking up - wait a few seconds and try again.");
  }
  const text = await response.text();
  let data: unknown = null;
  try {
    data = text ? JSON.parse(text) : null;
  } catch {
    data = text;
  }
  if (!response.ok) {
    const message =
      (data as { message?: string })?.message ??
      (typeof data === "string" && data ? data : `Request failed (${response.status})`);
    throw new ApiError(response.status, message);
  }
  return data as T;
}

export async function login(email: string, password: string) {
  const result = await apiFetch<{ token: string; user: SessionUser }>("/api/auth/login", {
    method: "POST",
    body: JSON.stringify({ email, password }),
  });
  saveSession(result.token, result.user);
  return result.user;
}

export type AuthConfig = {
  passwordLogin: boolean;
  googleLogin: boolean;
  emailOtpLogin: boolean;
  databasePersistence: boolean;
};

/** Which login methods the backend actually has configured. */
export async function fetchAuthConfig(): Promise<AuthConfig> {
  return apiFetch<AuthConfig>("/api/auth/config");
}

/** Full-page redirect into Google's consent screen (backend handles the rest). */
export function googleLoginUrl(): string {
  return `${API_BASE}/api/auth/oauth/google`;
}

export async function requestOtp(email: string): Promise<string> {
  const result = await apiFetch<{ message: string }>("/api/auth/otp/request", {
    method: "POST",
    body: JSON.stringify({ email }),
  });
  return result.message;
}

/**
 * Verifies an email code. Existing account: session saved, user
 * returned. New email: a pendingToken comes back instead, and
 * onboarding creates the shop before finishing the account - the
 * same hand-off a new Google user gets.
 */
export async function verifyOtp(
  email: string,
  code: string,
): Promise<{ user: SessionUser } | { pendingToken: string }> {
  const result = await apiFetch<{
    token: string | null;
    user: SessionUser | null;
    pendingToken: string | null;
  }>("/api/auth/otp/verify", {
    method: "POST",
    body: JSON.stringify({ email, code }),
  });
  if (result.pendingToken) {
    return { pendingToken: result.pendingToken };
  }
  if (!result.token || !result.user) {
    throw new ApiError(401, "That code did not work. Try again.");
  }
  saveSession(result.token, result.user);
  return { user: result.user };
}

/** Revokes the session on the server, then clears it locally. */
export async function logout() {
  try {
    await apiFetch("/api/auth/logout", { method: "POST" });
  } catch {
    // Local logout must still happen if the server is unreachable.
  }
  clearSession();
}

/**
 * Finishes signup for a verified email (Google or email code) once
 * the shop exists; saves the session the backend returns.
 */
export async function completeSignup(pendingToken: string, shopSlug: string) {
  const result = await apiFetch<{ token: string; user: SessionUser }>(
    "/api/auth/signup/complete",
    { method: "POST", body: JSON.stringify({ pendingToken, shopSlug }) },
  );
  saveSession(result.token, result.user);
  return result.user;
}

export type OrderStatus =
  | "PENDING"
  | "CONFIRMED"
  | "READY"
  | "DELIVERED"
  | "CANCELLED";

export type ShopOrder = {
  id: string;
  shopSlug: string;
  orderNumber: number;
  customerName: string;
  customerPhone: string;
  lines: {
    sku: string;
    productName: string;
    unitPricePaise: number;
    mrpPaise: number | null;
    quantity: number;
    lineTotalPaise: number;
  }[];
  subtotalPaise: number;
  savingsPaise: number;
  deliveryFeePaise: number;
  totalPaise: number;
  paymentMethod: PaymentMethod;
  deliveryAddress: string | null;
  note: string | null;
  source: "DASHBOARD" | "STOREFRONT";
  customerId: string | null;
  status: OrderStatus;
  createdAt: string;
  updatedAt: string;
};

/** Orders for the signed-in shop, newest handling is left to the caller. */
export async function fetchOrders(shopSlug: string): Promise<ShopOrder[]> {
  return apiFetch<ShopOrder[]>(`/api/shops/${encodeURIComponent(shopSlug)}/orders`);
}

/**
 * Moves an order along its lifecycle. The backend owns the transition
 * rules and returns 409 for an invalid jump, so the UI only offers the
 * next sensible step and shows the server message if it is refused.
 */
export async function updateOrderStatus(
  shopSlug: string,
  orderId: string,
  status: OrderStatus,
): Promise<ShopOrder> {
  return apiFetch<ShopOrder>(
    `/api/shops/${encodeURIComponent(shopSlug)}/orders/${orderId}/status`,
    { method: "PATCH", body: JSON.stringify({ status }) },
  );
}

/** Money is stored in paise everywhere; format only at display time. */
export function formatPaise(paise: number): string {
  return `₹${(paise / 100).toLocaleString("en-IN", {
    minimumFractionDigits: paise % 100 === 0 ? 0 : 2,
    maximumFractionDigits: 2,
  })}`;
}

/** Rupees typed by the shopkeeper -> paise stored by the backend. */
export function rupeesToPaise(rupees: string): number {
  return Math.round(Number(rupees) * 100);
}

export type Product = {
  id: string;
  shopSlug: string;
  name: string;
  sku: string;
  pricePaise: number;
  stockQuantity: number;
  category: string | null;
  description: string | null;
  unitLabel: string | null;
  imageUrl: string | null;
  mrpPaise: number | null;
  discountPercent: number;
  active: boolean;
  createdAt: string;
};

/** Storefront presentation fields the shopkeeper can set per product. */
export type ProductDetails = {
  category?: string;
  description?: string;
  unitLabel?: string;
  imageUrl?: string;
  mrpPaise?: number;
};

const shopPath = (shopSlug: string) =>
  `/api/shops/${encodeURIComponent(shopSlug)}`;

export function fetchProducts(shopSlug: string): Promise<Product[]> {
  return apiFetch<Product[]>(`${shopPath(shopSlug)}/products`);
}

export function createProduct(
  shopSlug: string,
  input: {
    name: string;
    sku: string;
    pricePaise: number;
    stockQuantity: number;
  } & ProductDetails,
): Promise<Product> {
  return apiFetch<Product>(`${shopPath(shopSlug)}/products`, {
    method: "POST",
    body: JSON.stringify(input),
  });
}

export function adjustStock(
  shopSlug: string,
  sku: string,
  delta: number,
): Promise<Product> {
  return apiFetch<Product>(
    `${shopPath(shopSlug)}/products/${encodeURIComponent(sku)}/stock`,
    { method: "PATCH", body: JSON.stringify({ delta }) },
  );
}

export type PaymentMethod = "CASH" | "UPI" | "UDHAAR";

export type Bill = {
  id: string;
  shopSlug: string;
  billNumber: number;
  lines: {
    sku: string;
    productName: string;
    unitPricePaise: number;
    quantity: number;
    lineTotalPaise: number;
  }[];
  totalPaise: number;
  paymentMethod: PaymentMethod;
  /** Set on UDHAAR bills; the total is posted to this customer's khata. */
  customerId: string | null;
  createdAt: string;
};

export function fetchBills(shopSlug: string): Promise<Bill[]> {
  return apiFetch<Bill[]>(`${shopPath(shopSlug)}/bills`);
}

/**
 * Creates a bill with an idempotency key: one UUID per billing
 * attempt, resent unchanged on retry, so the backend replays the
 * original bill instead of deducting stock or posting the udhaar
 * khata due twice.
 */
export function createBill(
  shopSlug: string,
  items: { sku: string; quantity: number }[],
  paymentMethod: PaymentMethod,
  customerId: string | undefined,
  idempotencyKey: string,
): Promise<Bill> {
  return apiFetch<Bill>(`${shopPath(shopSlug)}/bills`, {
    method: "POST",
    headers: { "Idempotency-Key": idempotencyKey },
    body: JSON.stringify({ items, paymentMethod, customerId }),
  });
}

/**
 * Creates an order with an idempotency key: one UUID per checkout
 * attempt, resent unchanged if the shopkeeper retries after a network
 * drop, so the backend replays the original order instead of
 * duplicating it.
 */
export function createOrder(
  shopSlug: string,
  input: {
    customerName: string;
    customerPhone: string;
    items: { sku: string; quantity: number }[];
  },
  idempotencyKey: string,
): Promise<ShopOrder> {
  return apiFetch<ShopOrder>(`${shopPath(shopSlug)}/orders`, {
    method: "POST",
    headers: { "Idempotency-Key": idempotencyKey },
    body: JSON.stringify(input),
  });
}

export type Customer = {
  id: string;
  shopSlug: string;
  name: string;
  phone: string;
  outstandingDuePaise: number;
  createdAt: string;
  updatedAt: string;
};

export type DueEntry = {
  id: string;
  customerId: string;
  shopSlug: string;
  type: "DUE" | "PAYMENT";
  amountPaise: number;
  balanceAfterPaise: number;
  note: string | null;
  createdAt: string;
};

export function fetchCustomers(
  shopSlug: string,
  onlyWithDues = false,
): Promise<Customer[]> {
  return apiFetch<Customer[]>(
    `${shopPath(shopSlug)}/customers?onlyWithDues=${onlyWithDues}`,
  );
}

export function createCustomer(
  shopSlug: string,
  input: { name: string; phone: string; openingDuePaise: number },
): Promise<Customer> {
  return apiFetch<Customer>(`${shopPath(shopSlug)}/customers`, {
    method: "POST",
    body: JSON.stringify(input),
  });
}

export function fetchDueEntries(
  shopSlug: string,
  customerId: string,
): Promise<DueEntry[]> {
  return apiFetch<DueEntry[]>(`${shopPath(shopSlug)}/customers/${customerId}/dues`);
}

/**
 * kind "dues" adds udhaar, "payments" records money received.
 * Payments carry an idempotency key (one UUID per attempt, kept
 * across retries) so a double-tap cannot reduce the balance twice.
 */
export function adjustDue(
  shopSlug: string,
  customerId: string,
  kind: "dues" | "payments",
  amountPaise: number,
  note?: string,
  idempotencyKey?: string,
): Promise<DueEntry> {
  return apiFetch<DueEntry>(
    `${shopPath(shopSlug)}/customers/${customerId}/${kind}`,
    {
      method: "POST",
      headers: idempotencyKey
        ? { "Idempotency-Key": idempotencyKey }
        : undefined,
      body: JSON.stringify({ amountPaise, note }),
    },
  );
}

/**
 * WhatsApp dues reminder link for one customer, or null when there
 * is nothing to remind about. The shopkeeper taps it and WhatsApp
 * opens with the message prefilled - nothing is sent server-side,
 * and the shopkeeper can edit before sending. Indian numbers are
 * normalized to the 91 country code wa.me expects.
 */
export function whatsappDueReminderUrl(
  customer: Customer,
  shopName: string,
): string | null {
  if (customer.outstandingDuePaise <= 0) return null;
  let digits = customer.phone.replace(/[^0-9]/g, "");
  if (digits.length === 11 && digits.startsWith("0")) {
    digits = digits.slice(1);
  }
  if (digits.length === 10 && /^[6-9]/.test(digits)) {
    digits = `91${digits}`;
  }
  if (!/^91[6-9][0-9]{9}$/.test(digits)) return null;
  const message =
    `Namaste ${customer.name} ji, this is a gentle reminder from ` +
    `${shopName}. Your outstanding udhaar balance is ` +
    `${formatPaise(customer.outstandingDuePaise)}. ` +
    `Please pay at your convenience. Thank you!`;
  return `https://wa.me/${digits}?text=${encodeURIComponent(message)}`;
}

export type SmartListingSuggestion = {
  description: string;
  category: string;
  unitLabel: string;
  tags: string[];
  offerText: string;
  /** Which generator answered, shown honestly in the UI. */
  provider: string;
};

/**
 * Asks the backend for editable store-page copy from the product
 * name. The suggestion never saves anything; the shopkeeper edits
 * the fields and saves through the normal product APIs.
 */
export function fetchSmartListing(
  shopSlug: string,
  input: {
    name: string;
    pricePaise?: number;
    unitLabel?: string;
    category?: string;
  },
): Promise<SmartListingSuggestion> {
  return apiFetch<SmartListingSuggestion>(
    `${shopPath(shopSlug)}/products/smart-listing`,
    { method: "POST", body: JSON.stringify(input) },
  );
}

export function createStaff(input: {
  email: string;
  password: string;
  role: "MANAGER" | "STAFF";
}): Promise<SessionUser> {
  return apiFetch<SessionUser>("/api/auth/staff", {
    method: "POST",
    body: JSON.stringify(input),
  });
}

export function updateProductDetails(
  shopSlug: string,
  sku: string,
  input: ProductDetails,
): Promise<Product> {
  return apiFetch<Product>(
    `${shopPath(shopSlug)}/products/${encodeURIComponent(sku)}/details`,
    { method: "PATCH", body: JSON.stringify(input) },
  );
}

export type StorefrontProduct = {
  sku: string;
  name: string;
  pricePaise: number;
  mrpPaise: number | null;
  discountPercent: number;
  category: string | null;
  description: string | null;
  unitLabel: string | null;
  imageUrl: string | null;
  inStock: boolean;
};

export type Storefront = {
  shop: {
    name: string;
    ownerName: string;
    type: string;
    city: string;
    slug: string;
  };
  /** Payee UPI id for checkout, null when the shop has not set one. */
  upiId: string | null;
  freeDeliveryAbovePaise: number;
  deliveryFeePaise: number;
  products: StorefrontProduct[];
};

/** Public catalog - no login, safe to share on WhatsApp/Instagram. */
export function fetchStorefront(slug: string): Promise<Storefront> {
  return apiFetch<Storefront>(`${shopPath(slug)}/storefront`);
}

export type CheckoutResult = {
  order: ShopOrder;
  upiPayUrl: string | null;
  paymentInstruction: string;
};

/**
 * Places a storefront order. One idempotency key per checkout attempt,
 * resent on retry, so a double-tap replays the same order. Payment is
 * UPI link / cash on delivery / udhaar khata - no gateway involved.
 */
export function checkoutStorefront(
  slug: string,
  input: {
    customerName: string;
    customerPhone: string;
    items: { sku: string; quantity: number }[];
    paymentMethod: PaymentMethod;
    deliveryAddress?: string;
    note?: string;
  },
  idempotencyKey: string,
): Promise<CheckoutResult> {
  return apiFetch<CheckoutResult>(`${shopPath(slug)}/storefront/checkout`, {
    method: "POST",
    headers: { "Idempotency-Key": idempotencyKey },
    body: JSON.stringify(input),
  });
}
