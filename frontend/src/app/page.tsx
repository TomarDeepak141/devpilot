"use client";

import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import { AppShell } from "@/components/app-shell";
import { api, getErrorMessage } from "@/lib/api";

type Workspace = { id: string; name: string; slug: string; createdAt: string };

function WorkspaceDashboard() {
  const [workspaces, setWorkspaces] = useState<Workspace[]>([]);
  const [name, setName] = useState("");
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const load = useCallback(async () => {
    setError("");
    try { setWorkspaces(await api<Workspace[]>("api/v1/workspaces")); }
    catch (reason) { setError(getErrorMessage(reason)); }
    finally { setLoading(false); }
  }, []);

  useEffect(() => { void load(); }, [load]);

  async function createWorkspace(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault(); setBusy(true); setError("");
    try {
      const created = await api<Workspace>("api/v1/workspaces", {
        method: "POST", body: JSON.stringify({ name }),
      });
      setWorkspaces((items) => [created, ...items]); setName("");
    } catch (reason) { setError(getErrorMessage(reason)); }
    finally { setBusy(false); }
  }

  return (
    <div>
      <div className="flex flex-col justify-between gap-6 sm:flex-row sm:items-end">
        <div><p className="text-xs font-semibold uppercase tracking-[0.22em] text-cyan-300">A clearer way to build</p><h1 className="mt-3 text-3xl font-semibold tracking-tight sm:text-4xl">Your workspaces, <em>in focus.</em></h1><p className="mt-3 max-w-xl text-sm leading-6 text-slate-400">Bring repositories, focused engineering work, and thoughtful reviews together in one calm place.</p></div>
        <div className="rounded-2xl border border-cyan-300/15 bg-cyan-300/5 px-5 py-4"><p className="text-xs text-slate-400">Workspace count</p><p className="mt-1 text-2xl font-semibold text-white">{workspaces.length}</p></div>
      </div>
      <section className="mt-10 grid gap-5 lg:grid-cols-[1fr_340px]">
        <div>
          <div className="mb-4 flex items-center justify-between"><h2 className="text-lg font-semibold">Workspace list</h2><span className="text-xs text-slate-500">Private to your team</span></div>
          {loading ? <div className="rounded-2xl border border-white/8 p-8 text-sm text-slate-400" role="status">Loading workspaces…</div> : error ? <div className="rounded-2xl border border-rose-400/20 bg-rose-400/5 p-8"><p role="alert" className="text-sm text-rose-200">{error}</p><button onClick={() => void load()} className="mt-4 rounded-full border border-white/10 px-4 py-2 text-sm font-semibold text-slate-300">Try again</button></div> :
            workspaces.length === 0 ? <div className="rounded-2xl border border-dashed border-white/15 bg-white/[0.02] p-10 text-center"><div className="mx-auto grid h-12 w-12 place-items-center rounded-2xl bg-white/5 text-xl">⌘</div><h3 className="mt-4 font-semibold">Start with a workspace</h3><p className="mx-auto mt-2 max-w-sm text-sm leading-6 text-slate-400">A workspace keeps your repositories, tasks and teammates together. Create one to connect your first codebase.</p></div> :
            <div className="grid gap-3 sm:grid-cols-2">{workspaces.map((workspace) => <Link key={workspace.id} href={`/workspaces/${workspace.id}`} className="group rounded-2xl border border-white/8 bg-[#101725] p-5 transition hover:-translate-y-0.5 hover:border-cyan-300/30 hover:bg-[#131d2d]"><div className="flex items-start justify-between"><div className="grid h-10 w-10 place-items-center rounded-xl bg-cyan-300/10 font-semibold text-cyan-200">{workspace.name.slice(0, 1).toUpperCase()}</div><span className="text-slate-600 transition group-hover:translate-x-1 group-hover:text-cyan-300">↗</span></div><h3 className="mt-5 font-semibold">{workspace.name}</h3><p className="mt-1 text-xs text-slate-500">{workspace.slug}</p><p className="mt-5 text-xs font-medium text-cyan-300">Open workspace →</p></Link>)}</div>}
        </div>
        <aside className="h-fit rounded-2xl border border-white/8 bg-[#101725] p-5">
          <p className="text-xs font-semibold uppercase tracking-[0.18em] text-cyan-300">New workspace</p><h2 className="mt-3 text-xl font-semibold">Create a place to build.</h2><p className="mt-2 text-sm leading-6 text-slate-400">You’ll become its owner and can invite teammates after they create DevPilot accounts.</p>
          <form onSubmit={createWorkspace} className="mt-6 space-y-3"><label className="block text-xs font-medium text-slate-300">Workspace name<input required maxLength={80} value={name} onChange={(e) => setName(e.target.value)} placeholder="e.g. Acme Engineering" className="mt-2 w-full rounded-xl border border-white/10 bg-[#0b111c] px-3 py-3 text-sm text-white outline-none focus:border-cyan-300/70" /></label>{error && <p role="alert" className="text-xs text-rose-300">{error}</p>}<button disabled={busy} className="w-full rounded-xl bg-cyan-300 px-4 py-3 text-sm font-semibold text-slate-950 hover:bg-cyan-200 disabled:opacity-60">{busy ? "Creating…" : "Create workspace"}</button></form>
        </aside>
      </section>
    </div>
  );
}

export default function Home() {
  return <AppShell><WorkspaceDashboard /></AppShell>;
}
