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
    <main className="auth-stage">
      <section className="auth-shell">
        <aside className="auth-story">
          <Link href="/login" className="auth-story-brand"><span className="auth-story-mark">D</span>devpilot<span className="app-brand-dot">.</span></Link>
          <p className="auth-story-kicker">Make room for better work</p>
          <h2 className="auth-story-title">From first thought to <em>pull request.</em></h2>
          <p className="auth-story-copy">A shared home for your repositories, focused engineering tasks, and thoughtful reviews.</p>
          <div className="auth-flow" aria-label="DevPilot workspace benefits">
            <div className="auth-flow-item"><span className="auth-flow-number">01</span> Keep projects and people together</div>
            <div className="auth-flow-item"><span className="auth-flow-number">02</span> Turn ideas into clear tasks</div>
            <div className="auth-flow-item"><span className="auth-flow-number">03</span> Stay in control of every change</div>
          </div>
          <p className="auth-story-note">Thoughtful engineering starts with clarity.</p>
        </aside>
        <div className="auth-panel">
          <p className="text-xs font-semibold uppercase tracking-[0.2em] text-cyan-300">Get started</p>
          <h1 className="mt-3 text-3xl font-semibold tracking-tight">Create your <em>account.</em></h1>
          <p className="mt-3 text-sm leading-6 text-slate-400">Set up your profile, then bring in a workspace and your team.</p>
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
        </div>
      </section>
    </main>
  );
}
