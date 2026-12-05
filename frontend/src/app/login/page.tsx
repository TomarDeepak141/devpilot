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
    <main className="grid min-h-screen place-items-center bg-[#080b12] px-5 py-12 text-slate-100">
      <section className="w-full max-w-md rounded-3xl border border-white/10 bg-[#101725] p-8 shadow-2xl shadow-black/30">
        <Link href="/" className="flex items-center gap-3 text-lg font-semibold"><span className="grid h-9 w-9 place-items-center rounded-xl bg-cyan-300 font-black text-slate-950">D</span>devpilot<span className="text-cyan-300">.</span></Link>
        <p className="mt-10 text-xs font-semibold uppercase tracking-[0.22em] text-cyan-300">Welcome back</p>
        <h1 className="mt-3 text-3xl font-semibold tracking-tight">Sign in to build.</h1>
        <p className="mt-2 text-sm leading-6 text-slate-400">Your repositories, tasks and reviewed changes are waiting.</p>
        <Suspense fallback={<div className="mt-8 text-sm text-slate-400">Loading…</div>}><LoginForm /></Suspense>
        <p className="mt-6 text-center text-sm text-slate-500">New to DevPilot? <Link className="font-medium text-cyan-300 hover:text-cyan-200" href="/register">Create an account</Link></p>
      </section>
    </main>
  );
}
