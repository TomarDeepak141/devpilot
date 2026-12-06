"use client";

import Link from "next/link";
import { useParams } from "next/navigation";
import { useCallback, useEffect, useMemo, useState } from "react";
import { AppShell } from "@/components/app-shell";
import { api, getErrorMessage } from "@/lib/api";

type Task = {
  id: string; workspaceId: string; repositoryId: string; createdBy: string;
  title: string; description: string; status: string; planJson?: string | null;
  failureReason?: string | null; createdAt: string; updatedAt: string;
  startedAt?: string | null; completedAt?: string | null;
};
type TaskEvent = { id: string; eventType: string; message: string; metadataJson?: string | null; createdAt: string };
type Execution = {
  id: string; taskId: string; status: string; runnerReference?: string | null;
  buildCommand?: string | null; testCommand?: string | null; stdout?: string | null; stderr?: string | null;
  patchSummary?: string | null; patchDiff?: string | null; baseCommitSha?: string | null;
  proposedBranch?: string | null; exitCode?: number | null; timedOut: boolean;
  durationMs?: number | null; failureReason?: string | null; createdAt: string;
  startedAt?: string | null; completedAt?: string | null;
};
type Plan = { objective?: string; assumptions?: string[]; steps?: string[]; likelyRelevantFiles?: string[]; validationCommands?: string[]; approvalBoundary?: string };
type PullRequest = { number: number; url: string; branchName: string; baseBranch: string; state: string };
type Approval = { task: Task; pullRequest: PullRequest };

const panel = "rounded-2xl border border-white/8 bg-[#101725] p-5";
const buttonPrimary = "rounded-xl bg-cyan-300 px-4 py-3 text-sm font-semibold text-slate-950 hover:bg-cyan-200 disabled:opacity-50";
const buttonSecondary = "rounded-xl border border-white/10 px-4 py-3 text-sm font-medium text-slate-200 hover:border-white/25 disabled:opacity-50";

function prettyStatus(status: string) { return status.replaceAll("_", " "); }
function parsePlan(value?: string | null): Plan | null {
  if (!value) return null;
  try { return JSON.parse(value) as Plan; } catch { return null; }
}
function formatDate(value?: string | null) {
  return value ? new Date(value).toLocaleString() : "—";
}

function TaskDetail() {
  const params = useParams<{ workspaceId: string; taskId: string }>();
  const { workspaceId, taskId } = params;
  const [task, setTask] = useState<Task | null>(null);
  const [events, setEvents] = useState<TaskEvent[]>([]);
  const [executions, setExecutions] = useState<Execution[]>([]);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [pullRequest, setPullRequest] = useState<PullRequest | null>(null);

  const load = useCallback(async (quiet = false) => {
    if (!quiet) setLoading(true);
    try {
      const [currentTask, currentEvents, currentExecutions] = await Promise.all([
        api<Task>(`api/v1/workspaces/${workspaceId}/tasks/${taskId}`),
        api<TaskEvent[]>(`api/v1/workspaces/${workspaceId}/tasks/${taskId}/events`),
        api<Execution[]>(`api/v1/workspaces/${workspaceId}/tasks/${taskId}/executions`),
      ]);
      setTask(currentTask); setEvents(currentEvents); setExecutions(currentExecutions);
    } catch (reason) { setError(getErrorMessage(reason)); }
    finally { if (!quiet) setLoading(false); }
  }, [workspaceId, taskId]);

  useEffect(() => { void load(); }, [load]);
  const shouldPoll = task !== null && ["IN_PROGRESS", "PLANNING"].includes(task.status);
  useEffect(() => {
    if (!shouldPoll) return;
    const timer = window.setInterval(() => { void load(true); }, 4000);
    return () => window.clearInterval(timer);
  }, [shouldPoll, load]);

  const plan = useMemo(() => parsePlan(task?.planJson), [task?.planJson]);
  const latestExecution = executions[0];
  const isActive = task?.status === "IN_PROGRESS" || task?.status === "PLANNING";

  async function runAction(action: "start" | "cancel" | "retry" | "approve") {
    setBusy(true); setError(""); setNotice("");
    try {
      if (action === "approve") {
        const result = await api<Approval>(`api/v1/workspaces/${workspaceId}/tasks/${taskId}/approve`, { method: "POST" });
        setTask(result.task); setPullRequest(result.pullRequest);
        setNotice(`Pull request #${result.pullRequest.number} created successfully.`);
      } else if (action === "retry") {
        await api<Execution>(`api/v1/workspaces/${workspaceId}/tasks/${taskId}/executions`, { method: "POST" });
        setNotice("A new isolated execution has been queued.");
      } else {
        await api<Task>(`api/v1/workspaces/${workspaceId}/tasks/${taskId}/${action}`, { method: "POST" });
        setNotice(action === "start" ? "Execution queued. DevPilot is preparing and validating a patch." : "Task cancellation requested.");
      }
      await load(true);
    } catch (reason) { setError(getErrorMessage(reason)); }
    finally { setBusy(false); }
  }

  if (loading) return <div className="text-sm text-slate-400">Loading task…</div>;
  if (!task) return <div className="rounded-2xl border border-rose-400/20 bg-rose-400/5 p-6"><p role="alert" className="text-sm text-rose-200">{error || "Task not found."}</p><button onClick={() => void load()} className="mt-4 rounded-full border border-white/10 px-4 py-2 text-sm font-semibold text-slate-300">Try again</button></div>;

  return (
    <div>
      <Link href={`/workspaces/${workspaceId}`} className="text-sm text-slate-500 hover:text-cyan-300">← Back to workspace</Link>
      <div className="mt-5 flex flex-col justify-between gap-5 lg:flex-row lg:items-start">
        <div className="max-w-3xl"><p className="text-xs font-semibold uppercase tracking-[0.2em] text-cyan-300">Engineering task</p><h1 className="mt-3 text-3xl font-semibold tracking-tight">{task.title}</h1><p className="mt-3 whitespace-pre-wrap text-sm leading-7 text-slate-400">{task.description}</p><p className="mt-4 text-xs text-slate-600">Created {formatDate(task.createdAt)}</p></div>
        <div className="flex flex-col items-start gap-3 lg:items-end"><span className="rounded-full border border-cyan-300/20 bg-cyan-300/5 px-3 py-1.5 text-xs font-semibold text-cyan-200">{prettyStatus(task.status)}</span><div className="flex flex-wrap gap-2">
          {task.status === "PENDING" && <button disabled={busy} onClick={() => void runAction("start")} className={buttonPrimary}>Start agent</button>}
          {isActive && <button disabled={busy} onClick={() => void runAction("cancel")} className={buttonSecondary}>Cancel task</button>}
          {task.status === "IN_PROGRESS" && latestExecution?.status === "FAILED" && <button disabled={busy} onClick={() => void runAction("retry")} className={buttonSecondary}>Retry execution</button>}
          {task.status === "REVIEW_REQUIRED" && <button disabled={busy} onClick={() => void runAction("approve")} className={buttonPrimary}>Approve and create PR</button>}
          <button disabled={busy} onClick={() => void load()} className={buttonSecondary}>Refresh</button>
        </div></div>
      </div>

      {error && <p role="alert" className="mt-6 rounded-xl border border-rose-400/20 bg-rose-400/10 px-4 py-3 text-sm text-rose-200">{error}</p>}
      {notice && <p role="status" className="mt-6 rounded-xl border border-emerald-400/20 bg-emerald-400/10 px-4 py-3 text-sm text-emerald-200">{notice}</p>}
      {task.failureReason && <div className="mt-5 rounded-xl border border-rose-400/20 bg-rose-400/5 p-4 text-sm text-rose-200">{task.failureReason}</div>}
      {pullRequest && <div className="mt-5 flex flex-col justify-between gap-3 rounded-2xl border border-emerald-300/20 bg-emerald-300/5 p-5 sm:flex-row sm:items-center"><div><p className="text-xs font-semibold uppercase tracking-wider text-emerald-300">Pull request created</p><p className="mt-1 font-semibold text-white">#{pullRequest.number} · {pullRequest.branchName}</p><p className="mt-1 text-xs text-slate-400">Target: {pullRequest.baseBranch}</p></div><a href={pullRequest.url} target="_blank" rel="noreferrer" className="rounded-xl bg-emerald-300 px-4 py-3 text-center text-sm font-semibold text-slate-950">Open on GitHub ↗</a></div>}

      <div className="mt-8 grid gap-5 xl:grid-cols-[minmax(0,1.1fr)_minmax(340px,.9fr)]">
        <div className="space-y-5">
          <section className={panel}>
            <div className="flex items-center justify-between"><h2 className="text-lg font-semibold">Implementation plan</h2><span className="text-xs text-slate-500">{plan ? "Ready" : "Preparing"}</span></div>
            {plan ? <>
              {plan.objective && <p className="mt-3 text-sm leading-6 text-slate-300">{plan.objective}</p>}
              {plan.steps && plan.steps.length > 0 && <div className="mt-5"><h3 className="text-xs font-semibold uppercase tracking-wider text-slate-500">Planned steps</h3><ol className="mt-3 space-y-3">{plan.steps.map((step, index) => <li key={index} className="flex gap-3 text-sm leading-6 text-slate-300"><span className="grid h-6 w-6 shrink-0 place-items-center rounded-lg bg-cyan-300/10 text-xs font-semibold text-cyan-200">{index + 1}</span>{step}</li>)}</ol></div>}
              {plan.assumptions && plan.assumptions.length > 0 && <div className="mt-5"><h3 className="text-xs font-semibold uppercase tracking-wider text-slate-500">Assumptions</h3><ul className="mt-2 list-disc space-y-1 pl-5 text-sm text-slate-400">{plan.assumptions.map((item, index) => <li key={index}>{item}</li>)}</ul></div>}
              {plan.likelyRelevantFiles && plan.likelyRelevantFiles.length > 0 && <div className="mt-5"><h3 className="text-xs font-semibold uppercase tracking-wider text-slate-500">Likely relevant files</h3><div className="mt-2 flex flex-wrap gap-2">{plan.likelyRelevantFiles.map((file) => <code key={file} className="rounded-lg bg-black/30 px-2 py-1 text-xs text-cyan-100">{file}</code>)}</div></div>}
              {plan.validationCommands && plan.validationCommands.length > 0 && <div className="mt-5"><h3 className="text-xs font-semibold uppercase tracking-wider text-slate-500">Validation commands</h3><ul className="mt-2 space-y-1">{plan.validationCommands.map((command) => <li key={command}><code className="text-xs text-emerald-200">{command}</code></li>)}</ul></div>}
            </> : <p className="mt-4 text-sm text-slate-500">The planning result is not available yet.</p>}
          </section>

          <section className={panel}>
            <div className="flex items-center justify-between"><h2 className="text-lg font-semibold">Execution history</h2><span className="text-xs text-slate-500">{executions.length} runs</span></div>
            {executions.length === 0 ? <p className="mt-4 text-sm text-slate-500">No execution has started. Start the agent when you are ready.</p> :
              <div className="mt-4 space-y-3">{executions.map((execution, index) => <article key={execution.id} className="rounded-xl border border-white/8 bg-black/15 p-4"><div className="flex flex-wrap items-center justify-between gap-2"><div><p className="text-sm font-semibold">Run {executions.length - index}</p><p className="mt-1 text-xs text-slate-500">{formatDate(execution.createdAt)}</p></div><span className="rounded-full border border-white/10 px-2.5 py-1 text-[11px] font-semibold text-cyan-200">{prettyStatus(execution.status)}</span></div>{execution.failureReason && <p className="mt-3 text-xs text-rose-300">{execution.failureReason}</p>}{execution.durationMs != null && <p className="mt-2 text-xs text-slate-500">Duration: {(execution.durationMs / 1000).toFixed(1)}s {execution.timedOut ? "· timed out" : ""}</p>}</article>)}</div>}
          </section>

          {latestExecution && <section className={panel}>
            <div className="flex flex-wrap items-center justify-between gap-2"><h2 className="text-lg font-semibold">Generated patch</h2>{latestExecution.proposedBranch && <code className="rounded-lg bg-black/30 px-2 py-1 text-xs text-cyan-100">{latestExecution.proposedBranch}</code>}</div>
            {latestExecution.patchSummary && <p className="mt-3 text-sm leading-6 text-slate-300">{latestExecution.patchSummary}</p>}
            {latestExecution.baseCommitSha && <p className="mt-2 text-xs text-slate-500">Base commit: <code>{latestExecution.baseCommitSha.slice(0, 12)}</code></p>}
            {latestExecution.patchDiff ? <div className="mt-4 overflow-hidden rounded-xl border border-white/10"><div className="border-b border-white/10 bg-black/20 px-3 py-2 text-xs text-slate-400">Unified diff · latest execution</div><pre className="max-h-[620px] overflow-auto bg-[#080d16] p-4 text-xs leading-6 text-slate-300"><code>{latestExecution.patchDiff}</code></pre></div> : <p className="mt-4 text-sm text-slate-500">The generated diff will appear here after patch generation.</p>}
            <div className="mt-4 grid gap-3 sm:grid-cols-2">
              <div className="rounded-xl bg-black/20 p-3"><p className="text-xs font-semibold uppercase tracking-wider text-slate-500">Build output</p><pre className="mt-2 max-h-48 overflow-auto whitespace-pre-wrap text-xs leading-5 text-slate-400">{latestExecution.stdout || "No standard output."}</pre></div>
              <div className="rounded-xl bg-black/20 p-3"><p className="text-xs font-semibold uppercase tracking-wider text-slate-500">Error output</p><pre className="mt-2 max-h-48 overflow-auto whitespace-pre-wrap text-xs leading-5 text-rose-200">{latestExecution.stderr || "No error output."}</pre></div>
            </div>
          </section>}
        </div>

        <aside className={panel}>
          <div className="flex items-center justify-between"><h2 className="text-lg font-semibold">Activity timeline</h2><span className="text-xs text-slate-500">{isActive ? "Live · 4s refresh" : "Latest events"}</span></div>
          {events.length === 0 ? <p className="mt-4 text-sm text-slate-500">Task activity will appear here.</p> :
            <ol className="mt-5 space-y-5">{events.map((event, index) => <li key={event.id} className="relative flex gap-3"><div className="flex flex-col items-center"><span className={`mt-1 h-2.5 w-2.5 rounded-full ${index === events.length - 1 ? "bg-cyan-300" : "bg-slate-600"}`}/>{index !== events.length - 1 && <span className="mt-2 h-full w-px bg-white/10"/>}</div><div className="min-w-0 pb-1"><p className="text-sm font-medium text-slate-200">{event.message}</p><p className="mt-1 text-[11px] uppercase tracking-wider text-cyan-300/80">{prettyStatus(event.eventType)}</p><p className="mt-1 text-[11px] text-slate-600">{formatDate(event.createdAt)}</p>{event.metadataJson && <details className="mt-2"><summary className="cursor-pointer text-xs text-slate-500">Event details</summary><pre className="mt-2 overflow-auto rounded-lg bg-black/20 p-2 text-[11px] text-slate-400">{event.metadataJson}</pre></details>}</div></li>)}</ol>}
        </aside>
      </div>
    </div>
  );
}

export default function TaskPage() {
  return <AppShell><TaskDetail /></AppShell>;
}
