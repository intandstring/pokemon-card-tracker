import { useStartSync, useSyncStatus } from '../api/catalog'

/**
 * Catalog freshness plus the manual sync trigger. Lives in the header because an
 * empty card search is almost always "the catalog was never synced", and the fix
 * should be one click from wherever that confusion happens.
 */
export default function SyncStatusBadge() {
  const { data: status } = useSyncStatus()
  const startSync = useStartSync()

  if (!status) return null

  const empty = status.totalCards === 0

  return (
    <div className="flex items-center gap-3 text-xs">
      {/* The counts are context, not the point — on a phone they'd wrap the header
          onto three lines, so below sm only the pulsing dot survives. */}
      {status.running ? (
        <span className="flex items-center gap-2 whitespace-nowrap text-muted">
          <span className="size-1.5 shrink-0 animate-pulse rounded-full bg-accent" />
          <span className="hidden sm:inline">
            Syncing… {status.totalCards.toLocaleString()} cards
          </span>
        </span>
      ) : (
        <span className="hidden whitespace-nowrap text-faint tabular sm:inline">
          {status.totalCards.toLocaleString()} cards · {status.totalSets} sets
        </span>
      )}

      <button
        type="button"
        onClick={() => startSync.mutate()}
        disabled={status.running || startSync.isPending}
        className="rounded-md border border-edge px-2.5 py-1 text-muted transition-colors hover:bg-raised hover:text-ink disabled:cursor-not-allowed disabled:opacity-40"
      >
        {empty ? 'Sync catalog' : 'Refresh'}
      </button>

      {!status.running && (status.lastResult?.skippedPages ?? 0) > 0 && (
        <span
          className="text-accent"
          title="pokemontcg.io refused some pages. Syncing again fills the gaps — writes are upserts, so re-running is safe."
        >
          {status.lastResult!.skippedPages} page(s) incomplete
        </span>
      )}

      {status.lastError && (
        <span className="max-w-60 truncate text-loss" title={status.lastError}>
          {status.lastError}
        </span>
      )}
    </div>
  )
}
