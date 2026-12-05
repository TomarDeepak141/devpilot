"use client";

import Link from "next/link";
import { useParams } from "next/navigation";
import { useCallback, useEffect, useState } from "react";
import { AppShell } from "@/components/app-shell";
import { api, getErrorMessage } from "@/lib/api";

type Workspace = { id: string; name: string; slug: string };
type ConnectedRepository = { id: string; githubRepositoryId: number; fullName: string; htmlUrl: string; defaultBranch: string; privateRepository: boolean };
type GitHubRepository = { id: number; fullName: string; htmlUrl: string; defaultBranch: string; privateRepository: boolean; description?: string; archived: boolean };
type GitHubConnection = { login: string; name?: string; scopes: string };

function WorkspaceContent() {
  const params = useParams<{ workspaceId: string }>();
  const workspaceId = params.workspaceId;
  const [workspace, setWorkspace] = useState<Workspace | null>(null);
  const [connected, setConnected] = useState<ConnectedRepository[]>([]);
  const [available, setAvailable] = useState<GitHubRepository[]>([]);
  const [connection, setConnection] = useState<GitHubConnection | null>(null);
  const [selected, setSelected] = useState("");
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  const load = useCallback(async () => {
    setLoading(true); setError("");
    try {
      const [ws, repos] = await Promise.all([
        api<Workspace>(`api/v1/workspaces/${workspaceId}`),
        api<ConnectedRepository[]>(`api/v1/integrations/github/workspaces/${workspaceId}/repositories`),
      ]);
      setWorkspace(ws); setConnected(repos);
      try {
        const account = await api<GitHubConnection>("api/v1/integrations/github/connection");
        setConnection(account);
        const remote = await api<GitHubRepository[]>("api/v1/integrations/github/repositories");
        setAvailable(remote.filter((repo) => !repo.archived));
      } catch { setConnection(null); setAvailable([]); }
    } catch (reason) { setError(getErrorMessage(reason)); }
    finally { setLoading(false); }
  }, [workspaceId]);

  useEffect(() => { void load(); }, [load]);

  async function connectGitHub() {
    setBusy(true); setError("");
    try {
      const result = await api<{ authorizationUrl: string }>("api/v1/integrations/github/authorize");
      window.location.assign(result.authorizationUrl);
    } catch (reason) { setError(getErrorMessage(reason)); setBusy(false); }
  }

  async function addRepository() {
    if (!selected) return;
    setBusy(true); setError(""); setNotice("");
    try {
      await api(`api/v1/integrations/github/workspaces/${workspaceId}/repositories`, {
        method: "POST", body: JSON.stringify({ githubRepositoryId: Number(selected) }),
      });
      setSelected(""); setNotice("Repository connected. Index it next to prepare DevPilot tasks."); await load();
    } catch (reason) { setError(getErrorMessage(reason)); }
    finally { setBusy(false); }
  }

  async function removeRepository(id: string) {
    setBusy(true); setError("");
    try {
      await api(`api/v1/integrations/github/workspaces/${workspaceId}/repositories/${id}`, { method: "DELETE" });
      await load();
    } catch (reason) { setError(getErrorMessage(reason)); }
    finally { setBusy(false); }
  }

  async function indexRepository(id: string) {
    setBusy(true); setError(""); setNotice("");
    try {
      await api(`api/v1/workspaces/${workspaceId}/repositories/${id}/intelligence/index`, { method: "POST" });
      setNotice("Repository indexed. It is ready for task creation in the next workflow milestone.");
    } catch (reason) { setError(getErrorMessage(reason)); }
    finally { setBusy(false); }
  }

  if (loading) return <div className="text-sm text-slate-400">Loading workspace…</div>;
  if (!workspace) return <div className="rounded-2xl border border-rose-400/20 bg-rose-400/5 p-6 text-sm text-rose-200">{error || "Workspace not found."}</div>;

  return (
    <div>
      <Link href="/" className="text-sm text-slate-500 hover:text-cyan-300">← All workspaces</Link>
      <div className="mt-5 flex flex-col justify-between gap-5 sm:flex-row sm:items-end">
        <div><p className="text-xs font-semibold uppercase tracking-[0.2em] text-cyan-300">Workspace</p><h1 className="mt-3 text-3xl font-semibold tracking-tight">{workspace.name}</h1><p className="mt-2 text-sm text-slate-400">Connect GitHub repositories to make them available for AI-assisted engineering tasks.</p></div>
        <div className="rounded-xl border border-white/8 bg-[#101725] px-4 py-3"><p className="text-xs text-slate-500">Connected repositories</p><p className="mt-1 text-xl font-semibold">{connected.length}</p></div>
      </div>
      {error && <p role="alert" className="mt-6 rounded-xl border border-rose-400/20 bg-rose-400/10 px-4 py-3 text-sm text-rose-200">{error}</p>}
      {notice && <p role="status" className="mt-6 rounded-xl border border-emerald-400/20 bg-emerald-400/10 px-4 py-3 text-sm text-emerald-200">{notice}</p>}
      <section className="mt-9 grid gap-5 lg:grid-cols-[1fr_360px]">
        <div className="space-y-4">
          <div className="flex items-center justify-between"><h2 className="text-lg font-semibold">Repositories</h2><button onClick={() => void load()} className="text-xs text-cyan-300 hover:text-cyan-200">Refresh</button></div>
          {connected.length === 0 ? <div className="rounded-2xl border border-dashed border-white/15 p-9 text-center"><p className="font-medium">No repositories connected yet</p><p className="mt-2 text-sm text-slate-400">Connect a GitHub repository to index its files and create your first task.</p></div> :
            connected.map((repo) => <article key={repo.id} className="rounded-2xl border border-white/8 bg-[#101725] p-5"><div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center"><div className="min-w-0"><a href={repo.htmlUrl} target="_blank" rel="noreferrer" className="font-semibold text-white hover:text-cyan-300">{repo.fullName} ↗</a><p className="mt-1 text-xs text-slate-500">{repo.privateRepository ? "Private" : "Public"} · default branch: {repo.defaultBranch}</p></div><div className="flex flex-wrap gap-2"><button disabled={busy} onClick={() => void indexRepository(repo.id)} className="rounded-lg bg-cyan-300/10 px-3 py-2 text-xs font-semibold text-cyan-200 hover:bg-cyan-300/20 disabled:opacity-50">Index repository</button><button disabled={busy} onClick={() => void removeRepository(repo.id)} className="rounded-lg border border-white/10 px-3 py-2 text-xs text-slate-400 hover:border-rose-400/30 hover:text-rose-200 disabled:opacity-50">Remove</button></div></div></article>)}
        </div>
        <aside className="h-fit rounded-2xl border border-white/8 bg-[#101725] p-5">
          <p className="text-xs font-semibold uppercase tracking-[0.18em] text-cyan-300">GitHub integration</p>
          {connection ? <>
            <div className="mt-4 flex items-center gap-3"><div className="grid h-10 w-10 place-items-center rounded-full bg-emerald-300/10 text-emerald-300">✓</div><div><p className="font-semibold">{connection.login}</p><p className="text-xs text-slate-500">GitHub account connected</p></div></div>
            <label className="mt-6 block text-xs font-medium text-slate-300">Choose a repository
              <select value={selected} onChange={(e) => setSelected(e.target.value)} className="mt-2 w-full rounded-xl border border-white/10 bg-[#0b111c] px-3 py-3 text-sm text-white outline-none focus:border-cyan-300/70">
                <option value="">Select from your GitHub repositories</option>
                {available.filter((repo) => !connected.some((item) => item.githubRepositoryId === repo.id)).map((repo) => <option key={repo.id} value={repo.id}>{repo.fullName}{repo.privateRepository ? " · private" : ""}</option>)}
              </select>
            </label>
            <button disabled={!selected || busy} onClick={() => void addRepository()} className="mt-3 w-full rounded-xl bg-cyan-300 px-4 py-3 text-sm font-semibold text-slate-950 hover:bg-cyan-200 disabled:opacity-50">Add repository</button>
            <p className="mt-4 text-xs leading-5 text-slate-500">Your token is encrypted by the backend and never sent to this browser.</p>
          </> : <>
            <p className="mt-3 text-sm leading-6 text-slate-400">Authorize DevPilot to list your repositories. Repository access is used for indexing and publishing changes you approve.</p>
            <button disabled={busy} onClick={() => void connectGitHub()} className="mt-5 w-full rounded-xl bg-white px-4 py-3 text-sm font-semibold text-slate-950 hover:bg-slate-200 disabled:opacity-50">{busy ? "Opening GitHub…" : "Connect GitHub"}</button>
          </>}
        </aside>
      </section>
    </div>
  );
}

export default function WorkspacePage() {
  return <AppShell><WorkspaceContent /></AppShell>;
}
