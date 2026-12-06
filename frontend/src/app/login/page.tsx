"use client";

import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { Suspense, useState } from "react";

function LoginForm() {
  const router = useRouter();
  const search = useSearchParams();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function submit(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true); setError("");
    try {
      const response = await fetch("/api/auth/login", {
        method: "POST", headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ email, password }),
      });
      const payload = await response.json();
      if (!response.ok) throw new Error(payload.message ?? "Unable to sign in.");
      const next = search.get("next");
      router.replace(next?.startsWith("/") && !next.startsWith("//") ? next : "/");
      router.refresh();
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : "Unable to sign in.");
    } finally { setBusy(false); }
  }

  return (
    <form onSubmit={submit} className="mt-8 space-y-5">
      <label className="block text-sm text-slate-300">Email address
        <input required type="email" autoComplete="email" value={email} onChange={(e) => setEmail(e.target.value)} className="mt-2 w-full rounded-xl border border-white/10 bg-[#0b111c] px-4 py-3 text-white outline-none transition focus:border-cyan-300/70" placeholder="you@company.com" />
      </label>
      <label className="block text-sm text-slate-300">Password
        <input required type="password" autoComplete="current-password" value={password} onChange={(e) => setPassword(e.target.value)} className="mt-2 w-full rounded-xl border border-white/10 bg-[#0b111c] px-4 py-3 text-white outline-none transition focus:border-cyan-300/70" placeholder="Your password" />
      </label>
      {error && <p role="alert" className="rounded-lg border border-rose-400/20 bg-rose-400/10 px-3 py-2 text-sm text-rose-200">{error}</p>}
      <button disabled={busy} className="w-full rounded-xl bg-cyan-300 px-4 py-3 font-semibold text-slate-950 transition hover:bg-cyan-200 disabled:opacity-60">{busy ? "Signing in…" : "Sign in"}</button>
    </form>
  );
}

export default function LoginPage() {
  return (
    <main className="auth-stage">
      <section className="auth-shell">
        <aside className="auth-story">
          <Link href="/" className="auth-story-brand"><span className="auth-story-mark">D</span>devpilot<span className="app-brand-dot">.</span></Link>
          <p className="auth-story-kicker">A calmer way to ship</p>
          <h2 className="auth-story-title">Good work, built <em>together.</em></h2>
          <p className="auth-story-copy">Bring your repositories into one clear workspace. Hand off focused tasks and review every change before it becomes a pull request.</p>
          <div className="auth-flow" aria-label="How DevPilot works">
            <div className="auth-flow-item"><span className="auth-flow-number">01</span> Connect a repository</div>
            <div className="auth-flow-item"><span className="auth-flow-number">02</span> Shape the work together</div>
            <div className="auth-flow-item"><span className="auth-flow-number">03</span> Review before it ships</div>
          </div>
          <p className="auth-story-note">Your code stays in your control.</p>
        </aside>
        <div className="auth-panel">
          <p className="text-xs font-semibold uppercase tracking-[0.2em] text-cyan-300">Welcome back</p>
          <h1 className="mt-3 text-3xl font-semibold tracking-tight">Sign in to <em>build.</em></h1>
          <p className="mt-3 text-sm leading-6 text-slate-400">Your repositories, tasks and reviewed changes are waiting.</p>
          <Suspense fallback={<div className="mt-8 text-sm text-slate-400">Loading sign-in…</div>}><LoginForm /></Suspense>
          <p className="mt-6 text-center text-sm text-slate-500">New to DevPilot? <Link className="font-medium text-cyan-300 hover:text-cyan-200" href="/register">Create an account</Link></p>
        </div>
      </section>
    </main>
  );
}
