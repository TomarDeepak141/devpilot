"use client";

import Link from "next/link";
import { useParams } from "next/navigation";
import { useCallback, useEffect, useMemo, useState } from "react";
import { AppShell } from "@/components/app-shell";
import { api, getErrorMessage } from "@/lib/api";

type Task = { id: string; title: string; status: string; createdAt: string };
type Repository = { id: string; fullName: string };
type Execution = { id: string; status: string; durationMs?: number | null };
type PullRequest = { id: string };

function Metric({ label, value, detail }: { label: string; value: string | number; detail: string }) {
  return <article className="rounded-2xl border border-white/8 bg-[#101725] p-5"><p className="text-xs font-medium uppercase tracking-wider text-slate-500">{label}</p><p className="mt-3 text-3xl font-semibold tabular-nums">{value}</p><p className="mt-2 text-xs text-slate-500">{detail}</p></article>;
}
function UsageContent() {
  const { workspaceId } = useParams<{ workspaceId: string }>();
  const [tasks, setTasks] = useState<Task[]>([]);
  const [repositories, setRepositories] = useState<Repository[]>([]);
  const [executions, setExecutions] = useState<Execution[]>([]);
  const [pullRequests, setPullRequests] = useState<PullRequest[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const load = useCallback(async () => {
    setLoading(true); setError("");
    try {
      const [taskList, repoList, prs] = await Promise.all([
        api<Task[]>(`api/v1/workspaces/${workspaceId}/tasks`),
        api<Repository[]>(`api/v1/integrations/github/workspaces/${workspaceId}/repositories`),
        api<PullRequest[]>(`api/v1/workspaces/${workspaceId}/tasks/pull-requests`),
      ]);
      setTasks(taskList); setRepositories(repoList); setPullRequests(prs);
      const runs = await Promise.all(taskList.map((task) => api<Execution[]>(`api/v1/workspaces/${workspaceId}/tasks/${task.id}/executions`)));
      setExecutions(runs.flat());
    } catch (reason) { setError(getErrorMessage(reason)); }
    finally { setLoading(false); }
  }, [workspaceId]);
  useEffect(() => { void load(); }, [load]);
  const stats = useMemo(() => {
    const counts = tasks.reduce<Record<string, number>>((all, task) => { all[task.status] = (all[task.status] || 0) + 1; return all; }, {});
    const completed = executions.filter((run) => run.status === "SUCCEEDED");
    const durations = executions.map((run) => run.durationMs).filter((value): value is number => value != null);
    return { counts, successful: completed.length, failed: executions.filter((run) => ["FAILED", "TIMED_OUT"].includes(run.status)).length, totalDuration: durations.reduce((sum, value) => sum + value, 0), averageDuration: durations.length ? durations.reduce((sum, value) => sum + value, 0) / durations.length : null };
  }, [tasks, executions]);
  return <div>
    <Link href={`/workspaces/${workspaceId}`} className="text-sm text-slate-500 hover:text-cyan-300">← Back to workspace</Link>
    <div className="mt-5 flex items-end justify-between gap-4"><div><p className="text-xs font-semibold uppercase tracking-[0.2em] text-cyan-300">Workspace analytics</p><h1 className="mt-2 text-3xl font-semibold">Usage</h1><p className="mt-2 text-sm text-slate-400">Execution and delivery activity recorded by DevPilot.</p></div><button onClick={() => void load()} className="rounded-xl border border-white/10 px-4 py-2 text-sm text-slate-300 hover:border-white/25">Refresh</button></div>
    {error && <p role="alert" className="mt-6 rounded-xl border border-rose-400/20 bg-rose-400/10 px-4 py-3 text-sm text-rose-200">{error}</p>}
    {loading ? <p className="mt-8 text-sm text-slate-400">Calculating usage…</p> : <>
      <div className="mt-8 grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <Metric label="Repositories" value={repositories.length} detail="Connected to this workspace" />
        <Metric label="Coding tasks" value={tasks.length} detail={`${stats.counts.COMPLETED || 0} completed · ${stats.counts.FAILED || 0} failed`} />
        <Metric label="Executions" value={executions.length} detail={`${stats.successful} passed · ${stats.failed} failed or timed out`} />
        <Metric label="Pull requests" value={pullRequests.length} detail="Created after human approval" />
      </div>
      <section className="mt-6 rounded-2xl border border-white/8 bg-[#101725] p-5"><h2 className="text-lg font-semibold">Execution performance</h2><div className="mt-5 grid gap-5 sm:grid-cols-2"><div><p className="text-xs uppercase tracking-wider text-slate-500">Recorded execution time</p><p className="mt-2 text-2xl font-semibold">{(stats.totalDuration / 60000).toFixed(1)} min</p></div><div><p className="text-xs uppercase tracking-wider text-slate-500">Average per completed run</p><p className="mt-2 text-2xl font-semibold">{stats.averageDuration == null ? "—" : `${(stats.averageDuration / 1000).toFixed(1)} sec`}</p></div></div><p className="mt-5 border-t border-white/8 pt-4 text-xs leading-5 text-slate-500">These figures are based on saved execution records. Model token counts and AI-provider costs are not currently persisted, so they are intentionally not estimated here.</p></section>
      <section className="mt-6 rounded-2xl border border-white/8 bg-[#101725] p-5"><h2 className="text-lg font-semibold">Task status breakdown</h2><div className="mt-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-3">{["PENDING","PLANNING","IN_PROGRESS","REVIEW_REQUIRED","COMPLETED","FAILED","CANCELLED"].map((status) => <div key={status} className="flex items-center justify-between rounded-xl bg-black/20 px-4 py-3"><span className="text-xs text-slate-400">{status.replaceAll("_"," ")}</span><span className="font-semibold tabular-nums">{stats.counts[status] || 0}</span></div>)}</div></section>
    </>}
  </div>;
}
export default function UsagePage() { return <AppShell><UsageContent /></AppShell>; }
