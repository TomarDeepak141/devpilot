import { cookies } from "next/headers";
import { NextRequest, NextResponse } from "next/server";

const API_URL = (process.env.DEVPILOT_API_URL ?? "http://localhost:8080").replace(/\/$/, "");
const ACCESS_COOKIE = "devpilot_access";
const REFRESH_COOKIE = "devpilot_refresh";
const cookieOptions = {
  httpOnly: true,
  secure: process.env.NODE_ENV === "production",
  sameSite: "lax" as const,
  path: "/",
};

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

  if (upstream.status === 401 && jar.get(REFRESH_COOKIE)?.value) {
    const refresh = await fetch(`${API_URL}/api/v1/auth/refresh`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ refreshToken: jar.get(REFRESH_COOKIE)!.value }),
      cache: "no-store",
    });
    if (refresh.ok) {
      const tokens = await refresh.json();
      accessToken = tokens.accessToken;
      responseCookies.accessToken = tokens.accessToken;
      responseCookies.refreshToken = tokens.refreshToken;
      upstream = await send(accessToken);
    } else {
      responseCookies.clear = true;
    }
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
