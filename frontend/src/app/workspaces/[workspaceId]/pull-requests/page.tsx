"use client";

import Link from "next/link";
import { useParams } from "next/navigation";
import { useCallback, useEffect, useState } from "react";
import { AppShell } from "@/components/app-shell";
import { api, getErrorMessage } from "@/lib/api";

type PullRequest = { id: string; taskId: string; repositoryFullName: string; number: number; url: string; branchName: string; baseBranch: string; headCommitSha: string; state: string; createdAt: string };
type Task = { id: string; title: string; status: string };

function PullRequestsContent() {
  const { workspaceId } = useParams<{ workspaceId: string }>();
  const [items, setItems] = useState<PullRequest[]>([]);
  const [tasks, setTasks] = useState<Task[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const load = useCallback(async () => {
    setLoading(true); setError("");
    try {
      const [prs, taskList] = await Promise.all([
        api<PullRequest[]>(`api/v1/workspaces/${workspaceId}/tasks/pull-requests`),
        api<Task[]>(`api/v1/workspaces/${workspaceId}/tasks`),
      ]);
      setItems(prs); setTasks(taskList);
    } catch (reason) { setError(getErrorMessage(reason)); }
    finally { setLoading(false); }
  }, [workspaceId]);
  useEffect(() => { void load(); }, [load]);
  const taskById = new Map(tasks.map((task) => [task.id, task]));
  return <div>
    <Link href={`/workspaces/${workspaceId}`} className="text-sm text-slate-500 hover:text-cyan-300">← Back to workspace</Link>
    <div className="mt-5 flex items-end justify-between gap-4"><div><p className="text-xs font-semibold uppercase tracking-[0.2em] text-cyan-300">Delivery</p><h1 className="mt-2 text-3xl font-semibold">Pull requests</h1><p className="mt-2 text-sm text-slate-400">Every pull request DevPilot has created after an explicit approval.</p></div><button onClick={() => void load()} className="rounded-xl border border-white/10 px-4 py-2 text-sm text-slate-300 hover:border-white/25">Refresh</button></div>
    {error && <p role="alert" className="mt-6 rounded-xl border border-rose-400/20 bg-rose-400/10 px-4 py-3 text-sm text-rose-200">{error}</p>}
    {loading ? <p className="mt-8 text-sm text-slate-400">Loading pull requests…</p> : items.length === 0 ? <div className="mt-8 rounded-2xl border border-dashed border-white/15 p-10 text-center"><p className="font-semibold">No pull requests yet</p><p className="mt-2 text-sm text-slate-400">Approve a validated task proposal to publish a branch and open a pull request.</p><Link href={`/workspaces/${workspaceId}`} className="mt-5 inline-block text-sm font-semibold text-cyan-300 hover:text-cyan-200">View coding tasks →</Link></div> :
      <div className="mt-8 space-y-3">{items.map((pr) => <article key={pr.id} className="rounded-2xl border border-white/8 bg-[#101725] p-5"><div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-start"><div className="min-w-0"><p className="text-xs text-cyan-300">{pr.repositoryFullName} · #{pr.number}</p><h2 className="mt-2 truncate text-lg font-semibold">{taskById.get(pr.taskId)?.title || "DevPilot task"}</h2><p className="mt-2 text-xs text-slate-500">Branch <code className="text-slate-300">{pr.branchName}</code> → <code className="text-slate-300">{pr.baseBranch}</code></p><p className="mt-2 text-xs text-slate-600">Created {new Date(pr.createdAt).toLocaleString()} · {pr.state}</p></div><div className="flex shrink-0 flex-wrap gap-2"><Link href={`/workspaces/${workspaceId}/tasks/${pr.taskId}`} className="rounded-xl border border-white/10 px-4 py-2.5 text-sm text-slate-300 hover:border-white/25">View task</Link><a href={pr.url} target="_blank" rel="noreferrer" className="rounded-xl bg-cyan-300 px-4 py-2.5 text-sm font-semibold text-slate-950 hover:bg-cyan-200">Open on GitHub ↗</a></div></div></article>)}</div>}
  </div>;
}
export default function PullRequestsPage() { return <AppShell><PullRequestsContent /></AppShell>; }
