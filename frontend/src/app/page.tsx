export default function Home() {
  return (
    <main className="flex min-h-screen items-center justify-center px-6">
      <section className="w-full max-w-2xl rounded-2xl border border-zinc-800 bg-zinc-950 p-10 shadow-2xl">
        <p className="mb-3 text-sm font-semibold uppercase tracking-[0.25em] text-sky-400">
          DevPilot
        </p>
        <h1 className="text-4xl font-semibold tracking-tight text-white sm:text-5xl">
          Ship better code, with a human in control.
        </h1>
        <p className="mt-5 max-w-xl leading-7 text-zinc-400">
          Connect a repository, describe an engineering task, and review a
          tested change before it becomes a pull request.
        </p>
        <div className="mt-8 inline-flex items-center gap-2 rounded-full border border-emerald-900 bg-emerald-950/50 px-4 py-2 text-sm text-emerald-300">
          <span className="h-2 w-2 rounded-full bg-emerald-400" />
          Project foundation initialized
        </div>
      </section>
    </main>
  );
}
