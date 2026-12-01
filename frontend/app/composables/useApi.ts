export interface ApiRequestOptions {
  method?: "GET" | "POST" | "PATCH" | "DELETE";
  body?: object;
}

interface ApiFailure {
  status?: number;
  statusCode?: number;
  data?: {
    status?: number;
    message?: string;
    fieldErrors?: Record<string, string>;
  };
}

export function useApi() {
  const fetcher = useRequestFetch();

  function request<T>(path: string, options: ApiRequestOptions = {}): Promise<T> {
    return fetcher<T>(path, {
      ...options,
      credentials: "include",
    });
  }

  return { request };
}

export function apiStatus(error: unknown): number | undefined {
  if (typeof error !== "object" || error === null) return undefined;
  const failure = error as ApiFailure;
  return failure.statusCode ?? failure.status ?? failure.data?.status;
}

export function apiMessage(error: unknown, fallback = "Something went wrong"): string {
  if (typeof error !== "object" || error === null) return fallback;
  const failure = error as ApiFailure;
  const firstFieldError = Object.values(failure.data?.fieldErrors ?? {})[0];
  return firstFieldError ?? failure.data?.message ?? fallback;
}
