const RETURN_PATH_BASE = "http://campus-events.invalid";
const STORAGE_PREFIX = "campus-payment-return:";

export function getSafePaymentReturnPath(
  value: unknown,
  fallback = "/tickets",
): string {
  if (typeof value !== "string" || value.length > 2048) return fallback;
  try {
    const target = new URL(value, RETURN_PATH_BASE);
    if (target.origin !== RETURN_PATH_BASE
      || target.pathname === "/payment"
      || target.pathname.startsWith("/payment/")
      || target.pathname === "/login"
      || target.pathname === "/register"
      || target.pathname.startsWith("/api/")) {
      return fallback;
    }
    return `${target.pathname}${target.search}${target.hash}`;
  } catch {
    return fallback;
  }
}

export function savePaymentReturnPath(referenceId: string, value: unknown): void {
  if (import.meta.client) {
    sessionStorage.setItem(
      `${STORAGE_PREFIX}${referenceId}`,
      getSafePaymentReturnPath(value),
    );
  }
}

export function consumePaymentReturnPath(referenceId: string): string | null {
  if (!import.meta.client) return null;
  const key = `${STORAGE_PREFIX}${referenceId}`;
  const value = sessionStorage.getItem(key);
  sessionStorage.removeItem(key);
  return value ? getSafePaymentReturnPath(value) : null;
}
