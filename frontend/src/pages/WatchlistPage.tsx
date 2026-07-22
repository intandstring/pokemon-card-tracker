import { Link } from 'react-router-dom'
import { useRemoveFromWatchlist, useWatchlist } from '../api/signals'
import ConfidenceBadge from '../components/ConfidenceBadge'
import Spinner from '../components/Spinner'
import { money } from '../lib/format'

export default function WatchlistPage() {
  const { data, isLoading } = useWatchlist()
  const remove = useRemoveFromWatchlist()

  if (isLoading) return <Spinner />
  if (!data) return null

  if (data.length === 0) {
    return (
      <div className="rounded-xl border border-edge bg-raised p-8 text-center">
        <h1 className="text-lg font-semibold">Nothing on your watchlist</h1>
        <p className="mx-auto mt-2 max-w-md text-sm text-muted">
          Watched cards are always captured in the nightly price snapshot, whatever they cost
          — so putting a card here starts building its history straight away.
        </p>
        <Link
          to="/opportunities"
          className="mt-4 inline-block rounded-md bg-accent px-4 py-2 text-sm font-medium text-surface transition-opacity hover:opacity-90"
        >
          Browse the board
        </Link>
      </div>
    )
  }

  return (
    <div className="flex flex-col gap-4">
      <h1 className="text-lg font-semibold tracking-tight">Watchlist</h1>

      <div className="min-w-0 overflow-hidden rounded-xl border border-edge bg-raised">
        <div className="overflow-x-auto">
          <table className="w-full min-w-md text-sm">
            <thead>
              <tr className="border-b border-edge text-left text-xs text-faint">
                <th className="px-4 py-2.5 font-normal">Card</th>
                <th className="px-4 py-2.5 text-right font-normal">Price</th>
                <th className="px-4 py-2.5 text-right font-normal">Target</th>
                <th className="px-4 py-2.5 text-right font-normal">Score</th>
                <th className="px-4 py-2.5" />
              </tr>
            </thead>
            <tbody>
              {data.map((item) => (
                <tr key={item.id} className="border-t border-edge/60 hover:bg-hover/40">
                  <td className="px-4 py-2.5">
                    <Link to={`/cards/${item.cardId}`} className="hover:text-accent">
                      {item.cardName}
                    </Link>
                    <span className="block text-xs text-faint">
                      {item.setName} · {item.printingLabel}
                    </span>
                  </td>
                  <td className="px-4 py-2.5 text-right tabular">{money(item.currentPrice)}</td>
                  <td className="px-4 py-2.5 text-right tabular">
                    {money(item.targetPrice)}
                    {item.targetMet && (
                      <span className="block text-xs text-gain">reached</span>
                    )}
                  </td>
                  <td className="px-4 py-2.5 text-right">
                    <span className="tabular">
                      {item.compositeScore === null ? '—' : Math.round(item.compositeScore)}
                    </span>
                    <span className="ml-2 inline-block align-middle">
                      <ConfidenceBadge confidence={item.confidence} />
                    </span>
                  </td>
                  <td className="px-4 py-2.5 text-right">
                    <button
                      type="button"
                      onClick={() => remove.mutate(item.id)}
                      className="rounded px-2 py-1 text-xs text-muted transition-colors hover:bg-loss/15 hover:text-loss"
                    >
                      Remove
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  )
}
