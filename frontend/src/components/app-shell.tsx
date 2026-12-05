"use client";

import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { api } from "@/lib/api";

type User = { id: string; email: string; displayName: string };

export function AppShell({ children }: { children: React.ReactNode }) {
  const pathname = usePathname();
  const workspaceMatch = pathname.match(/^\/workspaces\/([^/]+)/);
  const workspaceId = workspaceMatch?.[1];
  const router = useRouter();
  const [user, setUser] = useState<User | null>(null);
  const [ready, setReady] = useState(false);

  useEffect(() => {
    let active = true;
    api<User>("api/v1/auth/me")
      .then((profile) => { if (active) setUser(profile); })
      .catch(() => { if (active) router.replace("/login"); })
      .finally(() => { if (active) setReady(true); });
    return () => { active = false; };
  }, [router]);

  async function signOut() {
    await fetch("/api/auth/logout", { method: "POST" });
    router.replace("/login");
    router.refresh();
  }

  if (!ready || !user) {
    return <main className="grid min-h-screen place-items-center bg-[#080b12] text-sm text-slate-400">Loading your workspace…</main>;
  }

  return (
    <div className="min-h-screen bg-[#080b12] text-slate-100">
      <header className="sticky top-0 z-20 border-b border-white/8 bg-[#0b101a]/90 backdrop-blur-xl">
        <div className="mx-auto flex max-w-7xl items-center justify-between px-5 py-4 lg:px-8">
          <Link href="/" className="flex items-center gap-3">
            <span className="grid h-9 w-9 place-items-center rounded-xl bg-cyan-300 font-black text-slate-950">D</span>
            <span className="text-lg font-semibold tracking-tight">devpilot<span className="text-cyan-300">.</span></span>
          </Link>
          <nav className="hidden items-center gap-7 text-sm text-slate-400 md:flex">
            <Link className={pathname === "/" ? "text-white" : "hover:text-white"} href="/">Workspaces</Link>
            {workspaceId && <>
              <Link className={pathname === "/workspaces/" + workspaceId ? "text-cyan-300" : "hover:text-white"} href={"/workspaces/" + workspaceId}>Overview</Link>
              <Link className={pathname.includes("/pull-requests") ? "text-cyan-300" : "hover:text-white"} href={"/workspaces/" + workspaceId + "/pull-requests"}>Pull requests</Link>
              <Link className={pathname.includes("/usage") ? "text-cyan-300" : "hover:text-white"} href={"/workspaces/" + workspaceId + "/usage"}>Usage</Link>
              <Link className={pathname.includes("/settings") ? "text-cyan-300" : "hover:text-white"} href={"/workspaces/" + workspaceId + "/settings"}>Settings</Link>
            </>}
          </nav>
          <div className="flex items-center gap-3">
            <div className="hidden text-right sm:block">
              <p className="text-sm font-medium text-slate-200">{user.displayName}</p>
              <p className="text-xs text-slate-500">{user.email}</p>
            </div>
            <button onClick={signOut} className="rounded-lg border border-white/10 px-3 py-2 text-xs font-medium text-slate-300 transition hover:border-white/25 hover:text-white">Sign out</button>
          </div>
        </div>
      </header>
      <main className="mx-auto max-w-7xl px-5 py-10 lg:px-8">{children}</main>
    </div>
  );
}
