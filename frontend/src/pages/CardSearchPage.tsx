import { useState } from 'react'
import { useCardSearch, useSets, useSyncStatus } from '../api/catalog'
import { useDebounced } from '../lib/useDebounced'
import CardTile from '../components/CardTile'
import Spinner from '../components/Spinner'

export default function CardSearchPage() {
  const [nameInput, setNameInput] = useState('')
  const [setId, setSetId] = useState('')
  const [page, setPage] = useState(0)

  const name = useDebounced(nameInput)
  const { data: sets } = useSets()
  const { data: syncStatus } = useSyncStatus()
  const { data, isLoading, isError, error } = useCardSearch({ name, setId, page, pageSize: 24 })

  // Any filter change invalidates the current page number.
  function updateFilter(apply: () => void) {
    apply()
    setPage(0)
  }

  const catalogEmpty = syncStatus?.totalCards === 0

  return (
    <div className="flex flex-col gap-5">
      <div className="flex flex-wrap items-center gap-3">
        <input
          type="search"
          value={nameInput}
          onChange={(e) => updateFilter(() => setNameInput(e.target.value))}
          placeholder="Search cards by name…"
          className="min-w-64 flex-1 rounded-lg border border-edge bg-raised px-3.5 py-2 text-sm outline-none placeholder:text-faint focus:border-accent/60"
        />
        <select
          value={setId}
          onChange={(e) => updateFilter(() => setSetId(e.target.value))}
          className="rounded-lg border border-edge bg-raised px-3 py-2 text-sm outline-none focus:border-accent/60"
        >
          <option value="">All sets</option>
          {sets?.map((set) => (
            <option key={set.id} value={set.id}>
              {set.name}
            </option>
          ))}
        </select>
      </div>

      {catalogEmpty && !syncStatus?.running && (
        <div className="rounded-lg border border-edge bg-raised p-4 text-sm text-muted">
          The catalog is empty. Hit <span className="text-ink">Sync catalog</span> in the header to pull
          the card list from pokemontcg.io — it takes a few minutes and only needs doing once.
        </div>
      )}

      {isLoading && <Spinner label="Searching…" />}

      {isError && (
        <p className="rounded-lg border border-loss/40 bg-loss/10 p-4 text-sm text-loss">
          {(error as Error).message}
        </p>
      )}

      {data && (
        <>
          <p className="text-xs text-faint tabular">
            {data.totalItems.toLocaleString()} {data.totalItems === 1 ? 'card' : 'cards'}
          </p>

          <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6">
            {data.items.map((card) => (
              <CardTile key={card.id} card={card} />
            ))}
          </div>

          {data.items.length === 0 && (
            <p className="py-10 text-center text-sm text-faint">No cards match those filters.</p>
          )}

          {data.totalPages > 1 && (
            <div className="flex items-center justify-center gap-3 pt-2 text-sm">
              <button
                type="button"
                onClick={() => setPage((p) => Math.max(0, p - 1))}
                disabled={data.page === 0}
                className="rounded-md border border-edge px-3 py-1.5 text-muted transition-colors hover:bg-raised hover:text-ink disabled:cursor-not-allowed disabled:opacity-40"
              >
                Previous
              </button>
              <span className="text-faint tabular">
                {data.page + 1} / {data.totalPages}
              </span>
              <button
                type="button"
                onClick={() => setPage((p) => p + 1)}
                disabled={data.page + 1 >= data.totalPages}
                className="rounded-md border border-edge px-3 py-1.5 text-muted transition-colors hover:bg-raised hover:text-ink disabled:cursor-not-allowed disabled:opacity-40"
              >
                Next
              </button>
            </div>
          )}
        </>
      )}
    </div>
  )
}
