"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";

export default function RegisterPage() {
  const router = useRouter();
  const [displayName, setDisplayName] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function submit(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault(); setBusy(true); setError("");
    try {
      const response = await fetch("/api/auth/register", {
        method: "POST", headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ displayName, email, password }),
      });
      const payload = await response.json();
      if (!response.ok) throw new Error(payload.message ?? "Unable to create your account.");
      router.replace("/"); router.refresh();
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : "Unable to create your account.");
    } finally { setBusy(false); }
  }

  return (
    <main className="grid min-h-screen place-items-center bg-[#080b12] px-5 py-12 text-slate-100">
      <section className="w-full max-w-md rounded-3xl border border-white/10 bg-[#101725] p-8 shadow-2xl shadow-black/30">
        <Link href="/login" className="flex items-center gap-3 text-lg font-semibold"><span className="grid h-9 w-9 place-items-center rounded-xl bg-cyan-300 font-black text-slate-950">D</span>devpilot<span className="text-cyan-300">.</span></Link>
        <p className="mt-10 text-xs font-semibold uppercase tracking-[0.22em] text-cyan-300">Get started</p>
        <h1 className="mt-3 text-3xl font-semibold tracking-tight">Create your workspace account.</h1>
        <p className="mt-2 text-sm leading-6 text-slate-400">Bring your GitHub repositories. Keep every code change under human review.</p>
        <form onSubmit={submit} className="mt-8 space-y-5">
          <label className="block text-sm text-slate-300">Full name
            <input required maxLength={100} value={displayName} onChange={(e) => setDisplayName(e.target.value)} autoComplete="name" className="mt-2 w-full rounded-xl border border-white/10 bg-[#0b111c] px-4 py-3 text-white outline-none focus:border-cyan-300/70" placeholder="Your name" />
          </label>
          <label className="block text-sm text-slate-300">Email address
            <input required type="email" value={email} onChange={(e) => setEmail(e.target.value)} autoComplete="email" className="mt-2 w-full rounded-xl border border-white/10 bg-[#0b111c] px-4 py-3 text-white outline-none focus:border-cyan-300/70" placeholder="you@company.com" />
          </label>
          <label className="block text-sm text-slate-300">Password
            <input required minLength={12} maxLength={72} type="password" value={password} onChange={(e) => setPassword(e.target.value)} autoComplete="new-password" className="mt-2 w-full rounded-xl border border-white/10 bg-[#0b111c] px-4 py-3 text-white outline-none focus:border-cyan-300/70" placeholder="At least 12 characters" />
          </label>
          <p className="text-xs leading-5 text-slate-500">Use 12–72 UTF-8 bytes. A longer password may exceed the current BCrypt limit.</p>
          {error && <p role="alert" className="rounded-lg border border-rose-400/20 bg-rose-400/10 px-3 py-2 text-sm text-rose-200">{error}</p>}
          <button disabled={busy} className="w-full rounded-xl bg-cyan-300 px-4 py-3 font-semibold text-slate-950 transition hover:bg-cyan-200 disabled:opacity-60">{busy ? "Creating account…" : "Create account"}</button>
        </form>
        <p className="mt-6 text-center text-sm text-slate-500">Already registered? <Link className="font-medium text-cyan-300 hover:text-cyan-200" href="/login">Sign in</Link></p>
      </section>
    </main>
  );
}
