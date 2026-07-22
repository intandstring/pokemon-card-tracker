import { useState } from 'react'
import { Link } from 'react-router-dom'
import {
  useAddToWatchlist,
  useOpportunities,
  useRemoveFromWatchlist,
  useSignalWeights,
  useWatchlist,
} from '../api/signals'
import { useSets } from '../api/catalog'
import type { Confidence, OpportunityDto } from '../api/types/signals'
import ComponentBars from '../components/ComponentBars'
import ConfidenceBadge from '../components/ConfidenceBadge'
import Spinner from '../components/Spinner'
import { money, monthYear, shortDate } from '../lib/format'

const CONFIDENCE_FILTERS: { value: Confidence[]; label: string }[] = [
  { value: ['LOW', 'MODERATE', 'GOOD'], label: 'Low and above' },
  { value: ['MODERATE', 'GOOD'], label: 'Moderate and above' },
  { value: ['GOOD'], label: 'Good only' },
  { value: ['VERY_LOW', 'LOW', 'MODERATE', 'GOOD'], label: 'Everything, including guesses' },
]

export default function OpportunitiesPage() {
  const [maxPrice, setMaxPrice] = useState('')
  const [setId, setSetId] = useState('')
  const [confidenceIndex, setConfidenceIndex] = useState(0)
  const [includeOwned, setIncludeOwned] = useState(false)
  const [page, setPage] = useState(0)

  const { data: sets } = useSets()
  const { data: weights } = useSignalWeights()
  const { data, isLoading, isError, error } = useOpportunities({
    maxPrice: maxPrice === '' ? null : Number(maxPrice),
    setId,
    confidence: CONFIDENCE_FILTERS[confidenceIndex].value,
    includeOwned,
    page,
    pageSize: 12,
  })

  function change(apply: () => void) {
    apply()
    setPage(0)
  }

  return (
    <div className="flex flex-col gap-5">
      <header className="flex flex-col gap-1">
        <h1 className="text-lg font-semibold tracking-tight">Worth a look</h1>
        {/*
          The framing matters as much as the maths. This board describes what the
          numbers show; it does not tell anyone to buy anything, and the copy never
          implies it can see what happens next.
        */}
        <p className="max-w-3xl text-sm text-muted">
          Cards whose current price and recent behaviour are worth a second look. Every score
          shows its working below — read the components, not just the number. Nothing here is
          a prediction, and nothing here is advice.
        </p>
        {data?.computedOn && (
          <p className="text-xs text-faint">
            {data.scoredPrintings.toLocaleString()} printings scored · last computed{' '}
            {shortDate(data.computedOn)}
          </p>
        )}
      </header>

      <div className="flex flex-wrap items-center gap-3">
        <input
          type="number"
          min={0}
          value={maxPrice}
          onChange={(e) => change(() => setMaxPrice(e.target.value))}
          placeholder="Max price (USD)"
          className="w-44 rounded-lg border border-edge bg-raised px-3 py-2 text-sm outline-none placeholder:text-faint focus:border-accent/60"
        />
        <select
          value={setId}
          onChange={(e) => change(() => setSetId(e.target.value))}
          className="rounded-lg border border-edge bg-raised px-3 py-2 text-sm outline-none focus:border-accent/60"
        >
          <option value="">All sets</option>
          {sets?.map((s) => (
            <option key={s.id} value={s.id}>
              {s.name}
            </option>
          ))}
        </select>
        <select
          value={confidenceIndex}
          onChange={(e) => change(() => setConfidenceIndex(Number(e.target.value)))}
          className="rounded-lg border border-edge bg-raised px-3 py-2 text-sm outline-none focus:border-accent/60"
        >
          {CONFIDENCE_FILTERS.map((c, i) => (
            <option key={c.label} value={i}>
              {c.label}
            </option>
          ))}
        </select>
        <label className="flex items-center gap-2 text-sm text-muted">
          <input
            type="checkbox"
            checked={includeOwned}
            onChange={(e) => change(() => setIncludeOwned(e.target.checked))}
          />
          Include cards I own
        </label>
      </div>

      {weights && (
        <details className="rounded-xl border border-edge bg-raised p-4 text-sm">
          <summary className="cursor-pointer text-muted">How the score is built</summary>
          <ul className="mt-3 flex flex-col gap-2">
            {weights.map((w) => (
              <li key={w.code}>
                <span className="text-ink">{w.label}</span>{' '}
                <span className="text-faint tabular">({Math.round(w.weight * 100)}%)</span>
                {w.description && <p className="text-xs text-muted">{w.description}</p>}
              </li>
            ))}
          </ul>
          <p className="mt-3 text-xs text-faint">
            These weights are informed guesses. Once the app has graded its own past calls,
            they can be tuned against what actually happened rather than against intuition.
          </p>
        </details>
      )}

      {isLoading && <Spinner label="Scoring cards…" />}
      {isError && (
        <p className="rounded-lg border border-loss/40 bg-loss/10 p-4 text-sm text-loss">
          {(error as Error).message}
        </p>
      )}

      {data && data.items.length === 0 && (
        <p className="rounded-xl border border-edge bg-raised p-6 text-center text-sm text-muted">
          Nothing meets that bar yet. The engine needs a few weeks of nightly price captures
          before most components can say anything — until then, try loosening the confidence
          filter.
        </p>
      )}

      <div className="grid gap-4 lg:grid-cols-2">
        {data?.items.map((o) => (
          <OpportunityCard key={`${o.cardId}-${o.printingCode}`} opportunity={o} />
        ))}
      </div>

      {data && data.totalPages > 1 && (
        <div className="flex items-center justify-center gap-3 text-sm">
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
    </div>
  )
}

function OpportunityCard({ opportunity: o }: { opportunity: OpportunityDto }) {
  const { data: watchlist } = useWatchlist()
  const addToWatchlist = useAddToWatchlist()
  const removeFromWatchlist = useRemoveFromWatchlist()

  const existing = watchlist?.find(
    (w) => w.cardId === o.cardId && w.printingCode === o.printingCode,
  )

  return (
    <article className="flex gap-4 rounded-xl border border-edge bg-raised p-4">
      <Link to={`/cards/${o.cardId}`} className="shrink-0">
        {o.imageSmall ? (
          <img
            src={o.imageSmall}
            alt={o.cardName}
            loading="lazy"
            className="w-24 rounded-lg border border-edge"
          />
        ) : (
          <div className="flex h-32 w-24 items-center justify-center rounded-lg border border-edge text-xs text-faint">
            No image
          </div>
        )}
      </Link>

      <div className="flex min-w-0 flex-1 flex-col gap-2">
        <div className="flex items-start gap-2">
          <div className="min-w-0 flex-1">
            <Link to={`/cards/${o.cardId}`} className="font-medium hover:text-accent">
              {o.cardName}
            </Link>
            <p className="truncate text-xs text-faint">
              {o.setName}
              {o.cardNumber && ` · #${o.cardNumber}`} · {o.printingLabel}
              {o.setReleaseDate && ` · ${monthYear(o.setReleaseDate)}`}
            </p>
          </div>
          <div className="flex shrink-0 flex-col items-end gap-1">
            <span className="text-lg font-semibold tabular">
              {o.compositeScore === null ? '—' : Math.round(o.compositeScore)}
            </span>
            <ConfidenceBadge confidence={o.confidence} observedDays={o.observedDays} />
          </div>
        </div>

        <div className="flex flex-wrap items-baseline gap-x-3 text-sm">
          <span className="tabular">{money(o.currentPrice)}</span>
          {o.peak180 && (
            <span className="text-xs text-faint tabular">
              high {money(o.peak180)}
            </span>
          )}
          {o.owned && <span className="text-xs text-gain">in your collection</span>}
        </div>

        <p className="text-xs text-muted">{o.summary}</p>

        <ComponentBars components={o.components} />

        <div className="mt-auto pt-1">
          {existing ? (
            <button
              type="button"
              onClick={() => removeFromWatchlist.mutate(existing.id)}
              className="rounded-md border border-edge px-2.5 py-1 text-xs text-muted transition-colors hover:bg-hover hover:text-ink"
            >
              Watching — remove
            </button>
          ) : (
            <button
              type="button"
              onClick={() =>
                addToWatchlist.mutate({
                  cardId: o.cardId,
                  printingCode: o.printingCode,
                  note: null,
                  targetPrice: null,
                })
              }
              className="rounded-md border border-edge px-2.5 py-1 text-xs text-muted transition-colors hover:bg-hover hover:text-ink"
            >
              Watch
            </button>
          )}
        </div>
      </div>
    </article>
  )
}
