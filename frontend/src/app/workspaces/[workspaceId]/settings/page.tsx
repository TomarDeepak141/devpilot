"use client";

import Link from "next/link";
import { useParams } from "next/navigation";
import { useCallback, useEffect, useState } from "react";
import { AppShell } from "@/components/app-shell";
import { api, getErrorMessage } from "@/lib/api";

type Workspace = { id: string; name: string; slug: string };
type Member = { userId: string; email: string; displayName: string; role: string; joinedAt: string };
type Connection = { login: string; name?: string; scopes: string };
type Profile = { id: string; email: string; displayName: string };
const field = "mt-2 w-full rounded-xl border border-white/10 bg-[#0b111c] px-3 py-3 text-sm text-white outline-none focus:border-cyan-300/70";
const panel = "rounded-2xl border border-white/8 bg-[#101725] p-5";

function SettingsContent() {
  const { workspaceId } = useParams<{ workspaceId: string }>();
  const [workspace, setWorkspace] = useState<Workspace | null>(null);
  const [members, setMembers] = useState<Member[]>([]);
  const [connection, setConnection] = useState<Connection | null>(null);
  const [profile, setProfile] = useState<Profile | null>(null);
  const [name, setName] = useState("");
  const [email, setEmail] = useState("");
  const [busy, setBusy] = useState(false);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const load = useCallback(async () => {
    setLoading(true); setError("");
    try {
      const [ws, people, me] = await Promise.all([
        api<Workspace>(`api/v1/workspaces/${workspaceId}`),
        api<Member[]>(`api/v1/workspaces/${workspaceId}/members`),
        api<Profile>("api/v1/auth/me"),
      ]);
      setWorkspace(ws); setName(ws.name); setMembers(people); setProfile(me);
      try { setConnection(await api<Connection>("api/v1/integrations/github/connection")); }
      catch { setConnection(null); }
    } catch (reason) { setError(getErrorMessage(reason)); }
    finally { setLoading(false); }
  }, [workspaceId]);
  useEffect(() => { void load(); }, [load]);
  async function rename(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault(); setBusy(true); setError(""); setNotice("");
    try { const updated = await api<Workspace>(`api/v1/workspaces/${workspaceId}`, { method: "PUT", body: JSON.stringify({ name }) }); setWorkspace(updated); setName(updated.name); setNotice("Workspace name updated."); }
    catch (reason) { setError(getErrorMessage(reason)); } finally { setBusy(false); }
  }
  async function addMember(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault(); setBusy(true); setError(""); setNotice("");
    try { await api<Member>(`api/v1/workspaces/${workspaceId}/members`, { method: "POST", body: JSON.stringify({ email }) }); setEmail(""); setNotice("Workspace member added."); await load(); }
    catch (reason) { setError(getErrorMessage(reason)); } finally { setBusy(false); }
  }
  async function removeMember(userId: string) {
    setBusy(true); setError(""); setNotice("");
    try { await api(`api/v1/workspaces/${workspaceId}/members/${userId}`, { method: "DELETE" }); setNotice("Member removed."); await load(); }
    catch (reason) { setError(getErrorMessage(reason)); } finally { setBusy(false); }
  }
  async function disconnectGitHub() {
    if (!window.confirm("Disconnect the GitHub account? Existing workspace repositories will remain linked.")) return;
    setBusy(true); setError(""); setNotice("");
    try { await api("api/v1/integrations/github/connection", { method: "DELETE" }); setConnection(null); setNotice("GitHub account disconnected. Existing repository records were retained."); }
    catch (reason) { setError(getErrorMessage(reason)); } finally { setBusy(false); }
  }
  if (loading) return <div className="text-sm text-slate-400">Loading settings…</div>;
  if (!workspace) return <div className="text-sm text-rose-200">{error || "Workspace not found."}</div>;
  return <div>
    <Link href={`/workspaces/${workspaceId}`} className="text-sm text-slate-500 hover:text-cyan-300">← Back to workspace</Link>
    <div className="mt-5"><p className="text-xs font-semibold uppercase tracking-[0.2em] text-cyan-300">Configuration</p><h1 className="mt-2 text-3xl font-semibold">Settings</h1><p className="mt-2 text-sm text-slate-400">Manage workspace details, members, and connected services.</p></div>
    {error && <p role="alert" className="mt-6 rounded-xl border border-rose-400/20 bg-rose-400/10 px-4 py-3 text-sm text-rose-200">{error}</p>}
    {notice && <p role="status" className="mt-6 rounded-xl border border-emerald-400/20 bg-emerald-400/10 px-4 py-3 text-sm text-emerald-200">{notice}</p>}
    <div className="mt-8 grid gap-5 lg:grid-cols-2">
      <section className={panel}><h2 className="text-lg font-semibold">Workspace details</h2><form onSubmit={rename} className="mt-4"><label className="block text-xs font-medium text-slate-300">Workspace name<input required minLength={2} maxLength={80} value={name} onChange={(e) => setName(e.target.value)} className={field}/></label><p className="mt-2 text-xs text-slate-500">Slug: {workspace.slug}</p><button disabled={busy || name.trim() === workspace.name} className="mt-4 rounded-xl bg-cyan-300 px-4 py-3 text-sm font-semibold text-slate-950 disabled:opacity-50">Save workspace</button></form></section>
      <section className={panel}><h2 className="text-lg font-semibold">Your account</h2><p className="mt-4 text-sm text-slate-300">{profile?.displayName}</p><p className="mt-1 text-sm text-slate-500">{profile?.email}</p><p className="mt-4 text-xs leading-5 text-slate-500">Profile editing and password changes are not yet available in this release.</p></section>
      <section className={panel}><div className="flex items-center justify-between gap-3"><h2 className="text-lg font-semibold">Workspace members</h2><span className="text-xs text-slate-500">{members.length} members</span></div><form onSubmit={addMember} className="mt-4 flex flex-col gap-2 sm:flex-row"><input required type="email" value={email} onChange={(e) => setEmail(e.target.value)} placeholder="Existing DevPilot account email" className={field}/><button disabled={busy} className="shrink-0 rounded-xl bg-white px-4 py-3 text-sm font-semibold text-slate-950 disabled:opacity-50">Add member</button></form><p className="mt-2 text-xs text-slate-500">Only registered DevPilot users can be added. Owner/admin permissions are enforced by the backend.</p><div className="mt-5 divide-y divide-white/8">{members.map((member) => <div key={member.userId} className="flex items-center justify-between gap-3 py-3"><div className="min-w-0"><p className="truncate text-sm font-medium">{member.displayName}</p><p className="truncate text-xs text-slate-500">{member.email} · {member.role}</p></div>{member.role !== "OWNER" && <button disabled={busy} onClick={() => void removeMember(member.userId)} className="text-xs text-rose-300 hover:text-rose-200 disabled:opacity-50">Remove</button>}</div>)}</div></section>
      <section className={panel}><h2 className="text-lg font-semibold">GitHub connection</h2>{connection ? <><p className="mt-4 text-sm text-slate-300">Connected as <strong>{connection.login}</strong></p><p className="mt-1 text-xs text-slate-500">Granted scopes: {connection.scopes || "Not reported"}</p><button disabled={busy} onClick={() => void disconnectGitHub()} className="mt-5 rounded-xl border border-rose-400/25 px-4 py-3 text-sm font-medium text-rose-200 hover:bg-rose-400/10 disabled:opacity-50">Disconnect GitHub</button></> : <><p className="mt-4 text-sm text-slate-400">No GitHub account is currently connected.</p><Link href={`/workspaces/${workspaceId}`} className="mt-4 inline-block text-sm font-semibold text-cyan-300">Connect from workspace overview →</Link></>}</section>
    </div>
  </div>;
}
export default function SettingsPage() { return <AppShell><SettingsContent /></AppShell>; }
