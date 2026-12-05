import { cookies } from "next/headers";
import { NextRequest, NextResponse } from "next/server";

const API_URL = (process.env.DEVPILOT_API_URL ?? "http://localhost:8080").replace(/\/$/, "");
const ACCESS_COOKIE = "devpilot_access";
const REFRESH_COOKIE = "devpilot_refresh";

export async function POST(request: NextRequest, context: { params: Promise<{ action: string }> }) {
  const { action } = await context.params;
  if (!["login", "register", "logout"].includes(action)) {
    return NextResponse.json({ message: "Unsupported authentication action." }, { status: 404 });
  }

  const jar = await cookies();
  const refreshToken = jar.get(REFRESH_COOKIE)?.value;
  const input = action === "logout"
    ? { refreshToken: refreshToken ?? "" }
    : await request.json();

  try {
    let payload: Record<string, unknown> = {};
    if (action !== "logout" || refreshToken) {
      const upstream = await fetch(`${API_URL}/api/v1/auth/${action}`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(input),
        cache: "no-store",
      });
      payload = await upstream.json().catch(() => ({}));
      if (!upstream.ok && action !== "logout") {
        return NextResponse.json(
          { message: payload.message ?? payload.error ?? "Authentication failed." },
          { status: upstream.status },
        );
      }
    }

    const response = NextResponse.json(action === "logout"
      ? { message: "Signed out." }
      : { user: payload.user, accessTokenExpiresIn: payload.accessTokenExpiresIn });
    if (action === "logout") {
      response.cookies.set(ACCESS_COOKIE, "", { httpOnly: true, secure: process.env.NODE_ENV === "production", sameSite: "lax", path: "/", maxAge: 0 });
      response.cookies.set(REFRESH_COOKIE, "", { httpOnly: true, secure: process.env.NODE_ENV === "production", sameSite: "lax", path: "/", maxAge: 0 });
      return response;
    }

    const secure = process.env.NODE_ENV === "production";
    response.cookies.set(ACCESS_COOKIE, String(payload.accessToken), {
      httpOnly: true, secure, sameSite: "lax", path: "/",
      maxAge: Math.max(60, Number(payload.accessTokenExpiresIn ?? 900)),
    });
    response.cookies.set(REFRESH_COOKIE, String(payload.refreshToken), {
      httpOnly: true, secure, sameSite: "lax", path: "/", maxAge: 60 * 60 * 24 * 30,
    });
    return response;
  } catch {
    return NextResponse.json({ message: "Cannot reach the DevPilot API. Check that the backend is running." }, { status: 502 });
  }
}
