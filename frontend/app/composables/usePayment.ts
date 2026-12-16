import type { PaymentSession } from "~/types/api";
import { useApi } from "~/composables/useApi";

export function usePayment() {
  const api = useApi();

  function checkout(orderIds: string[], contactName: string): Promise<PaymentSession> {
    return api.request<PaymentSession>("/api/payments/checkout", {
      method: "POST",
      body: { orderIds, contactName },
    });
  }

  function get(referenceId: string): Promise<PaymentSession> {
    return api.request<PaymentSession>(`/api/payments/${encodeURIComponent(referenceId)}`);
  }

  function sync(referenceId: string): Promise<PaymentSession> {
    return api.request<PaymentSession>(
      `/api/payments/${encodeURIComponent(referenceId)}/sync`,
      { method: "POST" },
    );
  }

  return { checkout, get, sync };
}
