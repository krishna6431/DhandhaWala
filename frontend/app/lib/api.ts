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
    quantity: number;
    lineTotalPaise: number;
  }[];
  totalPaise: number;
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
