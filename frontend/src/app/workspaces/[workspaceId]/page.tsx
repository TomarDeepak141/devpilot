"use client";

import Link from "next/link";
import { useParams } from "next/navigation";
import { useCallback, useEffect, useState } from "react";
import { AppShell } from "@/components/app-shell";
import { api, ApiError, getErrorMessage } from "@/lib/api";

type Workspace = { id: string; name: string; slug: string };
type ConnectedRepository = { id: string; githubRepositoryId: number; fullName: string; htmlUrl: string; defaultBranch: string; privateRepository: boolean };
type GitHubRepository = { id: number; fullName: string; htmlUrl: string; defaultBranch: string; privateRepository: boolean; description?: string; archived: boolean };
type GitHubConnection = { login: string; name?: string; scopes: string };
type Task = { id: string; workspaceId: string; repositoryId: string; title: string; description: string; status: string; failureReason?: string; createdAt: string; updatedAt: string };

const panel = "rounded-2xl border border-white/8 bg-[#101725] p-5";
const field = "mt-2 w-full rounded-xl border border-white/10 bg-[#0b111c] px-3 py-3 text-sm text-white outline-none focus:border-cyan-300/70";

function WorkspaceContent() {
  const params = useParams<{ workspaceId: string }>();
  const workspaceId = params.workspaceId;
  const [workspace, setWorkspace] = useState<Workspace | null>(null);
  const [connected, setConnected] = useState<ConnectedRepository[]>([]);
  const [indexedRepositories, setIndexedRepositories] = useState<Record<string, boolean>>({});
  const [available, setAvailable] = useState<GitHubRepository[]>([]);
  const [connection, setConnection] = useState<GitHubConnection | null>(null);
  const [tasks, setTasks] = useState<Task[]>([]);
  const [selected, setSelected] = useState("");
  const [taskRepository, setTaskRepository] = useState("");
  const [taskTitle, setTaskTitle] = useState("");
  const [taskDescription, setTaskDescription] = useState("");
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  const load = useCallback(async () => {
    setLoading(true); setError("");
    try {
      const [ws, repos, taskList] = await Promise.all([
        api<Workspace>(`api/v1/workspaces/${workspaceId}`),
        api<ConnectedRepository[]>(`api/v1/integrations/github/workspaces/${workspaceId}/repositories`),
        api<Task[]>(`api/v1/workspaces/${workspaceId}/tasks`),
      ]);
      setWorkspace(ws); setConnected(repos); setTasks(taskList);
      const indexStates = await Promise.all(repos.map(async (repo) => {
        try {
          await api(`api/v1/workspaces/${workspaceId}/repositories/${repo.id}/intelligence`);
          return [repo.id, true] as const;
        } catch (reason) {
          if (reason instanceof ApiError && reason.status === 404) return [repo.id, false] as const;
          throw reason;
        }
      }));
      const indexed = Object.fromEntries(indexStates);
      setIndexedRepositories(indexed);
      setTaskRepository((current) => current && indexed[current] ? current : indexStates.find(([, ready]) => ready)?.[0] || "");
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
      setSelected(""); setNotice("Repository connected. Index it before creating a task."); await load();
    } catch (reason) { setError(getErrorMessage(reason)); }
    finally { setBusy(false); }
  }

  async function removeRepository(id: string) {
    setBusy(true); setError("");
    try {
      await api(`api/v1/integrations/github/workspaces/${workspaceId}/repositories/${id}`, { method: "DELETE" });
      if (taskRepository === id) setTaskRepository("");
      await load();
    } catch (reason) { setError(getErrorMessage(reason)); }
    finally { setBusy(false); }
  }

  async function indexRepository(id: string) {
    setBusy(true); setError(""); setNotice("");
    try {
      await api(`api/v1/workspaces/${workspaceId}/repositories/${id}/intelligence/index`, { method: "POST" });
      setIndexedRepositories((current) => ({ ...current, [id]: true }));
      setTaskRepository((current) => current || id);
      setNotice("Repository indexed successfully. You can now create a coding task.");
    } catch (reason) { setError(getErrorMessage(reason)); }
    finally { setBusy(false); }
  }

  async function createTask(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault(); setBusy(true); setError(""); setNotice("");
    try {
      const created = await api<Task>(`api/v1/workspaces/${workspaceId}/tasks`, {
        method: "POST",
        body: JSON.stringify({ repositoryId: taskRepository, title: taskTitle, description: taskDescription }),
      });
      window.location.assign(`/workspaces/${workspaceId}/tasks/${created.id}`);
    } catch (reason) { setError(getErrorMessage(reason)); setBusy(false); }
  }

  if (loading) return <div className="text-sm text-slate-400">Loading workspace…</div>;
  if (!workspace) return <div className="rounded-2xl border border-rose-400/20 bg-rose-400/5 p-6"><p role="alert" className="text-sm text-rose-200">{error || "Workspace not found."}</p><button onClick={() => void load()} className="mt-4 rounded-full border border-white/10 px-4 py-2 text-sm font-semibold text-slate-300">Try again</button></div>;

  return (
    <div>
      <Link href="/" className="text-sm text-slate-500 hover:text-cyan-300">← All workspaces</Link>
      <div className="mt-5 flex flex-col justify-between gap-5 sm:flex-row sm:items-end">
        <div><p className="text-xs font-semibold uppercase tracking-[0.2em] text-cyan-300">Workspace</p><h1 className="mt-3 text-3xl font-semibold tracking-tight">{workspace.name}</h1><p className="mt-2 text-sm text-slate-400">Connect a codebase, describe a change, and review the tested patch before publishing.</p></div>
        <div className="rounded-xl border border-white/8 bg-[#101725] px-4 py-3"><p className="text-xs text-slate-500">Repositories · Tasks</p><p className="mt-1 text-xl font-semibold">{connected.length} <span className="text-slate-600">·</span> {tasks.length}</p></div>
      </div>
      {error && <p role="alert" className="mt-6 rounded-xl border border-rose-400/20 bg-rose-400/10 px-4 py-3 text-sm text-rose-200">{error}</p>}
      {notice && <p role="status" className="mt-6 rounded-xl border border-emerald-400/20 bg-emerald-400/10 px-4 py-3 text-sm text-emerald-200">{notice}</p>}

      <section className="mt-8 grid gap-5 lg:grid-cols-[1fr_360px]">
        <div className="space-y-7">
          <div>
            <div className="mb-4 flex items-center justify-between"><h2 className="text-lg font-semibold">Repositories</h2><button onClick={() => void load()} className="text-xs text-cyan-300 hover:text-cyan-200">Refresh</button></div>
            {connected.length === 0 ? <div className="rounded-2xl border border-dashed border-white/15 p-8 text-center"><p className="font-medium">No repositories connected yet</p><p className="mt-2 text-sm text-slate-400">First connect your GitHub account, then add a repository below to get started.</p></div> :
              <div className="space-y-3">{connected.map((repo) => <article key={repo.id} className={panel}><div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center"><div className="min-w-0"><a href={repo.htmlUrl} target="_blank" rel="noreferrer" className="font-semibold text-white hover:text-cyan-300">{repo.fullName} ↗</a><p className="mt-1 text-xs text-slate-500">{repo.privateRepository ? "Private" : "Public"} · default branch: {repo.defaultBranch} · {indexedRepositories[repo.id] ? "Indexed" : "Needs indexing"}</p></div><div className="flex flex-wrap gap-2"><button disabled={busy} onClick={() => void indexRepository(repo.id)} className="rounded-lg bg-cyan-300/10 px-3 py-2 text-xs font-semibold text-cyan-200 hover:bg-cyan-300/20 disabled:opacity-50">{indexedRepositories[repo.id] ? "Refresh index" : "Index repository"}</button><button disabled={busy} onClick={() => void removeRepository(repo.id)} className="rounded-lg border border-white/10 px-3 py-2 text-xs text-slate-400 hover:border-rose-400/30 hover:text-rose-200 disabled:opacity-50">Remove</button></div></div></article>)}</div>}
          </div>

          <div>
            <div className="mb-4 flex items-center justify-between"><h2 className="text-lg font-semibold">Coding tasks</h2><span className="text-xs text-slate-500">{tasks.length} total</span></div>
            {tasks.length === 0 ? <div className="rounded-2xl border border-dashed border-white/15 p-8 text-center"><p className="font-medium">No tasks yet</p><p className="mt-2 text-sm text-slate-400">Create a task with a clear outcome and DevPilot will prepare an implementation plan.</p></div> :
              <div className="space-y-3">{tasks.map((task) => <Link key={task.id} href={`/workspaces/${workspaceId}/tasks/${task.id}`} className="block rounded-2xl border border-white/8 bg-[#101725] p-5 transition hover:border-cyan-300/25"><div className="flex flex-col justify-between gap-3 sm:flex-row sm:items-start"><div><h3 className="font-semibold text-white">{task.title}</h3><p className="mt-1 line-clamp-2 text-sm leading-6 text-slate-400">{task.description}</p></div><span className="w-fit rounded-full border border-white/10 px-3 py-1 text-[11px] font-semibold text-cyan-200">{task.status.replaceAll("_", " ")}</span></div><p className="mt-4 text-[11px] text-slate-600">Created {new Date(task.createdAt).toLocaleString()}</p></Link>)}</div>}
          </div>
        </div>

        <div className="space-y-5">
          <aside className={panel}>
            <p className="text-xs font-semibold uppercase tracking-[0.18em] text-cyan-300">New coding task</p><h2 className="mt-3 text-xl font-semibold">What should DevPilot build?</h2><p className="mt-2 text-sm leading-6 text-slate-400">Describe the expected behavior, constraints, and acceptance criteria. Be specific about what should change.</p>
            <form onSubmit={createTask} className="mt-5 space-y-4">
              <label className="block text-xs font-medium text-slate-300">Repository<select required value={taskRepository} onChange={(e) => setTaskRepository(e.target.value)} className={field}><option value="">{connected.some((repo) => indexedRepositories[repo.id]) ? "Choose an indexed repository" : "Connect, add and index a repository first"}</option>{connected.filter((repo) => indexedRepositories[repo.id]).map((repo) => <option key={repo.id} value={repo.id}>{repo.fullName}</option>)}</select></label>
              <label className="block text-xs font-medium text-slate-300">Task title<input required maxLength={200} value={taskTitle} onChange={(e) => setTaskTitle(e.target.value)} placeholder="Add password reset flow" className={field}/></label>
              <label className="block text-xs font-medium text-slate-300">Requirements<textarea required maxLength={12000} rows={6} value={taskDescription} onChange={(e) => setTaskDescription(e.target.value)} placeholder="Describe the current behavior, desired behavior, edge cases, and how it should be tested…" className={field}/></label>
              <button disabled={busy || !taskRepository || connected.length === 0} className="w-full rounded-xl bg-cyan-300 px-4 py-3 text-sm font-semibold text-slate-950 hover:bg-cyan-200 disabled:opacity-50">{busy ? "Preparing task…" : "Create task and plan"}</button>
              <p className="text-[11px] leading-5 text-slate-500">The repository must be indexed first. Creating a task does not modify GitHub.</p>
            </form>
          </aside>

          <aside className={panel}>
            <p className="text-xs font-semibold uppercase tracking-[0.18em] text-cyan-300">GitHub integration</p>
            {connection ? <>
              <div className="mt-4 flex items-center gap-3"><div className="grid h-10 w-10 place-items-center rounded-full bg-emerald-300/10 text-emerald-300">✓</div><div><p className="font-semibold">{connection.login}</p><p className="text-xs text-slate-500">GitHub account connected</p></div></div>
              <label className="mt-5 block text-xs font-medium text-slate-300">Add another repository<select value={selected} onChange={(e) => setSelected(e.target.value)} className={field}><option value="">Select from GitHub</option>{available.filter((repo) => !connected.some((item) => item.githubRepositoryId === repo.id)).map((repo) => <option key={repo.id} value={repo.id}>{repo.fullName}{repo.privateRepository ? " · private" : ""}</option>)}</select></label>
              <button disabled={!selected || busy} onClick={() => void addRepository()} className="mt-3 w-full rounded-xl bg-white px-4 py-3 text-sm font-semibold text-slate-950 hover:bg-slate-200 disabled:opacity-50">Add repository</button>
              <p className="mt-4 text-xs leading-5 text-slate-500">Your GitHub token remains encrypted on the backend.</p>
            </> : <>
              <p className="mt-3 text-sm leading-6 text-slate-400">Authorize DevPilot to list your repositories and publish changes only after approval.</p>
              <button disabled={busy} onClick={() => void connectGitHub()} className="mt-5 w-full rounded-xl bg-white px-4 py-3 text-sm font-semibold text-slate-950 hover:bg-slate-200 disabled:opacity-50">{busy ? "Opening GitHub…" : "Connect GitHub"}</button>
            </>}
          </aside>
        </div>
      </section>
    </div>
  );
}

export default function WorkspacePage() {
  return <AppShell><WorkspaceContent /></AppShell>;
}
