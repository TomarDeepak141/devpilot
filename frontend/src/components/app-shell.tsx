"use client";

import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { api, ApiError, getErrorMessage } from "@/lib/api";

type User = { id: string; email: string; displayName: string };

export function AppShell({ children }: { children: React.ReactNode }) {
  const pathname = usePathname();
  const workspaceMatch = pathname.match(/^\/workspaces\/([^/]+)/);
  const workspaceId = workspaceMatch?.[1];
  const router = useRouter();
  const [user, setUser] = useState<User | null>(null);
  const [ready, setReady] = useState(false);
  const [slow, setSlow] = useState(false);
  const [authError, setAuthError] = useState("");
  const [menuOpen, setMenuOpen] = useState(false);

  useEffect(() => {
    let active = true;
    const slowTimer = window.setTimeout(() => { if (active) setSlow(true); }, 7000);

    api<User>("api/v1/auth/me")
      .then((profile) => { if (active) setUser(profile); })
      .catch((reason) => {
        if (!active) return;
        if (reason instanceof ApiError && reason.status === 401) {
          const next = pathname.startsWith("/") && !pathname.startsWith("//") ? pathname : "/";
          router.replace(`/login?next=${encodeURIComponent(next)}`);
        } else {
          setAuthError(getErrorMessage(reason));
        }
      })
      .finally(() => { if (active) setReady(true); });

    return () => { active = false; window.clearTimeout(slowTimer); };
  }, [pathname, router]);

  async function signOut() {
    try { await fetch("/api/auth/logout", { method: "POST" }); }
    finally { router.replace("/login"); router.refresh(); }
  }

  if (!ready) {
    return (
      <main className="app-start" role="status" aria-live="polite">
        <div className="app-start-brand"><span className="app-start-mark">D</span><span>devpilot<span className="app-brand-dot">.</span></span></div>
        <div className="app-start-progress" aria-hidden="true" />
        <h1 className="app-start-title">{slow ? "Waking up your workspace." : "Getting your workspace ready."}</h1>
        <p className="app-start-copy">{slow ? "The free API service may be starting after a quiet period. This can take a little while; you can keep this page open." : "Checking your session and preparing your workspace."}</p>
        {slow && <div className="app-start-actions"><Link className="app-start-link" href="/login">Go to sign in</Link></div>}
      </main>
    );
  }

  if (!user) {
    return (
      <main className="app-start" role="alert">
        <div className="app-start-brand"><span className="app-start-mark">D</span><span>devpilot<span className="app-brand-dot">.</span></span></div>
        <h1 className="app-start-title">We couldn’t open your workspace.</h1>
        <p className="app-start-copy">{authError || "Your session may have expired. Sign in again, or retry after the API service is available."}</p>
        <div className="app-start-actions">
          <Link className="app-start-link" href={`/login?next=${encodeURIComponent(pathname)}`}>Sign in</Link>
          <button className="app-start-retry" onClick={() => window.location.reload()}>Try again</button>
        </div>
      </main>
    );
  }

  return (
    <div className="app-frame min-h-screen">
      <header className="app-header">
        <div className="app-header-inner">
          <Link href="/" className="app-brand" onClick={() => setMenuOpen(false)}>
            <span className="app-brand-mark">D</span>
            <span>devpilot<span className="app-brand-dot">.</span></span>
          </Link>
          <button
            className="app-menu-toggle"
            type="button"
            aria-expanded={menuOpen}
            aria-controls="app-primary-navigation"
            onClick={() => setMenuOpen((open) => !open)}
          >{menuOpen ? "Close" : "Menu"}</button>
          <nav id="app-primary-navigation" className={`app-nav${menuOpen ? " is-open" : ""}`} aria-label="Primary navigation">
            <Link href="/" aria-current={pathname === "/" ? "page" : undefined} onClick={() => setMenuOpen(false)}>Workspaces</Link>
            {workspaceId && <>
              <Link href={`/workspaces/${workspaceId}`} aria-current={pathname === `/workspaces/${workspaceId}` ? "page" : undefined} onClick={() => setMenuOpen(false)}>Overview</Link>
              <Link href={`/workspaces/${workspaceId}/pull-requests`} aria-current={pathname.includes("/pull-requests") ? "page" : undefined} onClick={() => setMenuOpen(false)}>Pull requests</Link>
              <Link href={`/workspaces/${workspaceId}/usage`} aria-current={pathname.includes("/usage") ? "page" : undefined} onClick={() => setMenuOpen(false)}>Usage</Link>
              <Link href={`/workspaces/${workspaceId}/settings`} aria-current={pathname.includes("/settings") ? "page" : undefined} onClick={() => setMenuOpen(false)}>Settings</Link>
            </>}
          </nav>
          <div className="app-header-account">
            <div className="hidden text-right sm:block">
              <p className="text-sm font-medium text-slate-200">{user.displayName}</p>
              <p className="text-xs text-slate-500">{user.email}</p>
            </div>
            <button onClick={signOut} className="app-signout">Sign out</button>
          </div>
        </div>
      </header>
      <main className="app-content">{children}</main>
    </div>
  );
}
