import { cookies } from "next/headers";
import { NextRequest, NextResponse } from "next/server";

const API_URL = (process.env.DEVPILOT_API_URL ?? "http://localhost:8080").replace(/\/$/, "");
const ACCESS_COOKIE = "devpilot_access";
const REFRESH_COOKIE = "devpilot_refresh";
type RefreshedTokens = { accessToken: string; refreshToken: string };
const refreshInFlight = new Map<string, Promise<RefreshedTokens | null>>();
const cookieOptions = {
  httpOnly: true,
  secure: process.env.NODE_ENV === "production",
  sameSite: "lax" as const,
  path: "/",
};

async function refreshSession(refreshToken: string): Promise<RefreshedTokens | null> {
  const existing = refreshInFlight.get(refreshToken);
  if (existing) return existing;

  const pending = fetch(`${API_URL}/api/v1/auth/refresh`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ refreshToken }),
    cache: "no-store",
  }).then(async (refresh) => {
    if (!refresh.ok) return null;
    const tokens = await refresh.json();
    if (typeof tokens.accessToken !== "string" || typeof tokens.refreshToken !== "string") return null;
    return { accessToken: tokens.accessToken, refreshToken: tokens.refreshToken };
  });

  refreshInFlight.set(refreshToken, pending);
  try {
    return await pending;
  } finally {
    if (refreshInFlight.get(refreshToken) === pending) refreshInFlight.delete(refreshToken);
  }
}

async function proxy(request: NextRequest, context: { params: Promise<{ path: string[] }> }) {
  const { path } = await context.params;
  const safePath = path.map((part) => encodeURIComponent(part)).join("/");
  const target = `${API_URL}/${safePath}${request.nextUrl.search}`;
  const jar = await cookies();
  const body = ["GET", "HEAD"].includes(request.method) ? undefined : await request.text();

  const send = (token?: string) => fetch(target, {
    method: request.method,
    headers: {
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(body ? { "Content-Type": request.headers.get("content-type") ?? "application/json" } : {}),
    },
    body,
    cache: "no-store",
  });

  let accessToken = jar.get(ACCESS_COOKIE)?.value;
  let upstream = await send(accessToken);
  const responseCookies: { accessToken?: string; refreshToken?: string; clear?: boolean } = {};
  let sessionExpired = false;

  const authRequired = () => upstream.status === 401
    && upstream.headers.get("X-DevPilot-Auth-Required") === "true";

  if (authRequired()) {
    const refreshToken = jar.get(REFRESH_COOKIE)?.value;
    const tokens = refreshToken ? await refreshSession(refreshToken) : null;
    if (tokens) {
      accessToken = tokens.accessToken;
      responseCookies.accessToken = tokens.accessToken;
      responseCookies.refreshToken = tokens.refreshToken;
      upstream = await send(accessToken);
      if (authRequired()) {
        responseCookies.clear = true;
        sessionExpired = true;
      }
    } else {
      responseCookies.clear = true;
      sessionExpired = true;
    }
  }

  if (sessionExpired) {
    const response = NextResponse.json(
      { message: "Your sign-in expired. Please sign in again." },
      { status: 401, headers: { "cache-control": "no-store", "x-devpilot-session-expired": "true" } },
    );
    response.cookies.set(ACCESS_COOKIE, "", { ...cookieOptions, maxAge: 0 });
    response.cookies.set(REFRESH_COOKIE, "", { ...cookieOptions, maxAge: 0 });
    return response;
  }

  const headers = new Headers();
  const contentType = upstream.headers.get("content-type");
  if (contentType) headers.set("content-type", contentType);
  headers.set("cache-control", "no-store");
  const response = new NextResponse(upstream.body, { status: upstream.status, headers });

  if (responseCookies.accessToken && responseCookies.refreshToken) {
    response.cookies.set(ACCESS_COOKIE, responseCookies.accessToken, {
      ...cookieOptions, maxAge: 900,
    });
    response.cookies.set(REFRESH_COOKIE, responseCookies.refreshToken, {
      ...cookieOptions, maxAge: 60 * 60 * 24 * 30,
    });
  } else if (responseCookies.clear) {
    response.cookies.set(ACCESS_COOKIE, "", { ...cookieOptions, maxAge: 0 });
    response.cookies.set(REFRESH_COOKIE, "", { ...cookieOptions, maxAge: 0 });
  }
  return response;
}

export const GET = proxy;
export const POST = proxy;
export const PUT = proxy;
export const PATCH = proxy;
export const DELETE = proxy;
