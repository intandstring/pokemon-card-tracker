import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { useCard } from '../api/catalog'
import type { PriceDto } from '../api/types/catalog'
import AddHoldingDialog from '../components/AddHoldingDialog'
import { PriceHistoryChart } from '../components/charts'
import Spinner from '../components/Spinner'
import { money, monthYear, shortDate } from '../lib/format'

export default function CardDetailPage() {
  const { id } = useParams<{ id: string }>()
  const { data: card, isLoading, isError, error } = useCard(id)
  const [adding, setAdding] = useState(false)

  if (isLoading) return <Spinner />
  if (isError) {
    return (
      <p className="rounded-lg border border-loss/40 bg-loss/10 p-4 text-sm text-loss">
        {(error as Error).message}
      </p>
    )
  }
  if (!card) return null

  // Grouped by source so TCGplayer's per-printing rows and Cardmarket's single
  // block are never mistaken for each other — they are different currencies and
  // different definitions of "price".
  const bySource = card.prices.reduce<Record<string, PriceDto[]>>((acc, price) => {
    ;(acc[price.sourceCode] ??= []).push(price)
    return acc
  }, {})

  return (
    <div className="flex flex-col gap-6">
      <Link to="/cards" className="text-sm text-muted transition-colors hover:text-ink">
        ← Cards
      </Link>

      <div className="grid gap-6 md:grid-cols-[minmax(0,20rem)_1fr]">
        <div>
          {card.imageLarge && (
            <img
              src={card.imageLarge}
              alt={card.name}
              className="w-full rounded-xl border border-edge"
            />
          )}
        </div>

        {/* min-w-0 is load-bearing: a grid item defaults to min-width:auto, so without
            it the price table's intrinsic width pushes the whole page sideways instead
            of scrolling inside its own overflow container. */}
        <div className="flex min-w-0 flex-col gap-5">
          <div>
            <h1 className="text-2xl font-semibold tracking-tight">{card.name}</h1>
            <p className="mt-1 text-sm text-muted">
              {card.set.name}
              {card.number && ` · #${card.number}`}
              {card.rarity && ` · ${card.rarity}`}
              {card.set.releaseDate && ` · ${monthYear(card.set.releaseDate)}`}
            </p>
            {card.artist && <p className="mt-1 text-xs text-faint">Illustrated by {card.artist}</p>}

            <button
              type="button"
              onClick={() => setAdding(true)}
              className="mt-3 rounded-md bg-accent px-3.5 py-1.5 text-sm font-medium text-surface transition-opacity hover:opacity-90"
            >
              Add to collection
            </button>
          </div>

          <PriceHistoryChart cardId={card.id} />

          {card.prices.length === 0 ? (
            <p className="rounded-lg border border-edge bg-raised p-4 text-sm text-muted">
              No price data for this card. Cards with no active listings are common in older
              sets and in bulk commons.
            </p>
          ) : (
            Object.entries(bySource).map(([source, prices]) => (
              <PriceTable key={source} source={source} prices={prices} />
            ))
          )}
        </div>
      </div>

      {adding && <AddHoldingDialog card={card} onClose={() => setAdding(false)} />}
    </div>
  )
}

function PriceTable({ source, prices }: { source: string; prices: PriceDto[] }) {
  const currency = prices[0]?.currency ?? 'USD'
  const isCardmarket = source === 'cardmarket'

  return (
    <section className="overflow-hidden rounded-xl border border-edge bg-raised">
      <div className="flex items-baseline justify-between border-b border-edge px-4 py-2.5">
        <h2 className="text-sm font-medium capitalize">{source}</h2>
        <span className="text-xs text-faint">
          {currency} · updated {shortDate(prices[0]?.sourceUpdatedOn)}
        </span>
      </div>

      <div className="overflow-x-auto">
        <table className="w-full text-sm">
          <thead>
            <tr className="text-left text-xs text-faint">
              <th className="px-4 py-2 font-normal">Printing</th>
              <th className="px-4 py-2 text-right font-normal">Value</th>
              {isCardmarket ? (
                <>
                  <th className="px-4 py-2 text-right font-normal">1d avg</th>
                  <th className="px-4 py-2 text-right font-normal">7d avg</th>
                  <th className="px-4 py-2 text-right font-normal">30d avg</th>
                </>
              ) : (
                <>
                  <th className="px-4 py-2 text-right font-normal">Low</th>
                  <th className="px-4 py-2 text-right font-normal">Mid</th>
                  <th className="px-4 py-2 text-right font-normal">High</th>
                </>
              )}
            </tr>
          </thead>
          <tbody>
            {prices.map((price) => (
              <tr key={price.printingCode} className="border-t border-edge/60">
                <td className="px-4 py-2.5">{price.printingLabel}</td>
                <td className="px-4 py-2.5 text-right font-medium tabular">
                  {money(price.valuation, currency)}
                </td>
                {isCardmarket ? (
                  <>
                    <td className="px-4 py-2.5 text-right text-muted tabular">
                      {money(price.avg1, currency)}
                    </td>
                    <td className="px-4 py-2.5 text-right text-muted tabular">
                      {money(price.avg7, currency)}
                    </td>
                    <td className="px-4 py-2.5 text-right text-muted tabular">
                      {money(price.avg30, currency)}
                    </td>
                  </>
                ) : (
                  <>
                    <td className="px-4 py-2.5 text-right text-muted tabular">
                      {money(price.low, currency)}
                    </td>
                    <td className="px-4 py-2.5 text-right text-muted tabular">
                      {money(price.mid, currency)}
                    </td>
                    <td className="px-4 py-2.5 text-right text-muted tabular">
                      {money(price.high, currency)}
                    </td>
                  </>
                )}
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {isCardmarket && (
        <p className="border-t border-edge px-4 py-2 text-xs text-faint">
          Rolling averages. A 7-day average above the 30-day is the first sign of a card
          turning upward — the signal engine leans on exactly this comparison.
        </p>
      )}
    </section>
  )
}
