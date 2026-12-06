export class ApiError extends Error {
  status: number;
  constructor(message: string, status: number) {
    super(message);
    this.name = "ApiError";
    this.status = status;
  }
}

export async function api<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers);
  if (init.body && !headers.has("Content-Type")) headers.set("Content-Type", "application/json");
  const response = await fetch(`/api/backend/${path.replace(/^\/+/, "")}`, {
    ...init,
    credentials: "same-origin",
    headers,
    cache: "no-store",
  });
  if (response.status === 204) return undefined as T;
  if (response.status === 401 && response.headers.get("x-devpilot-session-expired") === "true"
      && typeof window !== "undefined" && !window.location.pathname.startsWith("/login")) {
    const next = `${window.location.pathname}${window.location.search}`;
    window.location.replace(`/login?next=${encodeURIComponent(next)}`);
  }
  const payload = await response.json().catch(() => null);
  if (!response.ok) {
    const message = payload?.message ?? payload?.error ?? `Request failed with status ${response.status}.`;
    throw new ApiError(message, response.status);
  }
  return payload as T;
}

export function getErrorMessage(error: unknown): string {
  if (error instanceof TypeError) return "We couldn’t reach the API service. It may be waking after a quiet period; try again in a moment.";
  return error instanceof Error ? error.message : "Something went wrong. Please try again.";
}
