import { useState } from 'react'
import { Link } from 'react-router-dom'
import clsx from 'clsx'
import { useCollection, useDeleteHolding } from '../api/collection'
import { useCard } from '../api/catalog'
import type { HoldingDto, PortfolioSummaryDto } from '../api/types/collection'
import AddHoldingDialog from '../components/AddHoldingDialog'
import { PortfolioValueChart } from '../components/charts'
import Spinner from '../components/Spinner'
import { money, percent, shortDate } from '../lib/format'

export default function CollectionPage() {
  const { data, isLoading, isError, error } = useCollection()
  const deleteHolding = useDeleteHolding()
  const [editingId, setEditingId] = useState<number | null>(null)

  const editing = data?.holdings.find((h) => h.id === editingId)

  if (isLoading) return <Spinner label="Valuing your collection…" />
  if (isError) {
    return (
      <p className="rounded-lg border border-loss/40 bg-loss/10 p-4 text-sm text-loss">
        {(error as Error).message}
      </p>
    )
  }
  if (!data) return null

  if (data.holdings.length === 0) {
    return (
      <div className="rounded-xl border border-edge bg-raised p-8 text-center">
        <h1 className="text-lg font-semibold">Nothing in your collection yet</h1>
        <p className="mx-auto mt-2 max-w-md text-sm text-muted">
          Find a card and add it — pick the exact printing and condition, and what you paid.
          Once cards are in here, the daily price history starts building against them.
        </p>
        <Link
          to="/cards"
          className="mt-4 inline-block rounded-md bg-accent px-4 py-2 text-sm font-medium text-surface transition-opacity hover:opacity-90"
        >
          Browse cards
        </Link>
      </div>
    )
  }

  return (
    <div className="flex flex-col gap-5">
      <PortfolioSummary summary={data.summary} />

      <PortfolioValueChart />

      {/*
        min-w-0 stops the table's intrinsic width from widening the flex column, and the
        inner overflow-x-auto lets it scroll inside its own box instead. Without both,
        a narrow window scrolls the whole page sideways.
      */}
      <div className="@container min-w-0 overflow-hidden rounded-xl border border-edge bg-raised">
        <div className="overflow-x-auto">
          <table className="w-full min-w-md text-sm">
            <thead>
              <tr className="border-b border-edge text-left text-xs text-faint">
                <th className="px-4 py-2.5 font-normal">Card</th>
                <th className="hidden px-4 py-2.5 font-normal @2xl:table-cell">Printing</th>
                <th className="px-4 py-2.5 text-center font-normal">Cond.</th>
                <th className="px-4 py-2.5 text-right font-normal">Qty</th>
                <th className="hidden px-4 py-2.5 text-right font-normal @xl:table-cell">Paid</th>
                <th className="px-4 py-2.5 text-right font-normal">Value</th>
                <th className="px-4 py-2.5 text-right font-normal">Gain</th>
                <th className="px-4 py-2.5" />
              </tr>
            </thead>
            <tbody>
              {data.holdings.map((holding) => (
                <HoldingRow
                  key={holding.id}
                  holding={holding}
                  onEdit={() => setEditingId(holding.id)}
                  onDelete={() => deleteHolding.mutate(holding.id)}
                />
              ))}
            </tbody>
          </table>
        </div>
      </div>

      {editing && <EditHoldingDialog holding={editing} onClose={() => setEditingId(null)} />}
    </div>
  )
}

function PortfolioSummary({ summary }: { summary: PortfolioSummaryDto }) {
  const gainPositive = summary.unrealizedGainLoss >= 0

  return (
    <div className="flex flex-col gap-3">
      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <Stat label="Market value" value={money(summary.totalMarketValue)} />
        <Stat label="Cost basis" value={money(summary.totalCostBasis)} />
        <Stat
          label="Unrealised gain"
          value={money(summary.unrealizedGainLoss)}
          sub={summary.unrealizedGainLossPercent === null
            ? undefined
            : percent(summary.unrealizedGainLossPercent)}
          tone={gainPositive ? 'gain' : 'loss'}
        />
        <Stat
          label="Cards"
          value={summary.totalCopies.toLocaleString()}
          sub={`${summary.distinctCards} distinct`}
        />
      </div>

      {/*
        The honest caveat. Gain is measured only where both a cost and a price exist,
        so anything excluded gets said out loud rather than silently folded into the
        headline number.
      */}
      {(summary.holdingsWithoutCost > 0 || summary.unpricedHoldings > 0) && (
        <p className="rounded-lg border border-edge bg-raised px-4 py-2.5 text-xs text-muted">
          {summary.holdingsWithoutCost > 0 && (
            <>
              Gain is measured across the{' '}
              <span className="text-ink">
                {money(summary.comparableMarketValue)}
              </span>{' '}
              of cards that have a recorded purchase price.{' '}
              <span className="text-ink">{summary.holdingsWithoutCost}</span>{' '}
              {summary.holdingsWithoutCost === 1 ? 'holding has' : 'holdings have'} none — pack
              pulls and trades — so they count toward value but not toward gain.{' '}
            </>
          )}
          {summary.unpricedHoldings > 0 && (
            <>
              <span className="text-ink">{summary.unpricedHoldings}</span>{' '}
              {summary.unpricedHoldings === 1 ? 'holding has' : 'holdings have'} no market price
              for that printing and {summary.unpricedHoldings === 1 ? 'is' : 'are'} excluded from
              the total rather than counted as zero.
            </>
          )}
        </p>
      )}
    </div>
  )
}

function Stat({
  label,
  value,
  sub,
  tone,
}: {
  label: string
  value: string
  sub?: string
  tone?: 'gain' | 'loss'
}) {
  return (
    <div className="rounded-xl border border-edge bg-raised px-4 py-3">
      <p className="text-xs text-faint">{label}</p>
      <p
        className={clsx(
          'mt-1 text-xl font-semibold tabular',
          tone === 'gain' && 'text-gain',
          tone === 'loss' && 'text-loss',
        )}
      >
        {value}
      </p>
      {sub && <p className="mt-0.5 text-xs text-faint tabular">{sub}</p>}
    </div>
  )
}

function HoldingRow({
  holding,
  onEdit,
  onDelete,
}: {
  holding: HoldingDto
  onEdit: () => void
  onDelete: () => void
}) {
  const gain = holding.gainLoss

  return (
    <tr className="border-t border-edge/60 hover:bg-hover/40">
      <td className="px-4 py-2.5">
        <Link to={`/cards/${holding.cardId}`} className="hover:text-accent">
          {holding.cardName}
        </Link>
        <span className="block text-xs text-faint">
          {holding.setName}
          {holding.cardNumber && ` · #${holding.cardNumber}`}
          {/* Printing folds up into this line when the column is hidden. */}
          <span className="@2xl:hidden"> · {holding.printingLabel}</span>
        </span>
      </td>
      <td className="hidden px-4 py-2.5 text-muted @2xl:table-cell">{holding.printingLabel}</td>
      <td className="px-4 py-2.5 text-center">
        <span
          className="rounded border border-edge px-1.5 py-0.5 text-xs text-muted"
          title={holding.conditionLabel}
        >
          {holding.conditionAbbreviation}
        </span>
      </td>
      <td className="px-4 py-2.5 text-right tabular">{holding.quantity}</td>
      <td className="hidden px-4 py-2.5 text-right text-muted tabular @xl:table-cell">
        {money(holding.acquiredPrice)}
        {holding.acquiredDate && (
          <span className="block text-xs text-faint">{shortDate(holding.acquiredDate)}</span>
        )}
      </td>
      <td className="px-4 py-2.5 text-right font-medium tabular">
        {holding.marketValue === null ? (
          <span className="text-faint" title="No market price for this printing">
            Unpriced
          </span>
        ) : (
          money(holding.marketValue)
        )}
      </td>
      <td
        className={clsx(
          'px-4 py-2.5 text-right tabular',
          gain === null && 'text-faint',
          gain !== null && gain >= 0 && 'text-gain',
          gain !== null && gain < 0 && 'text-loss',
        )}
      >
        {gain === null ? '—' : money(gain)}
        {holding.gainLossPercent !== null && (
          <span className="block text-xs opacity-70">{percent(holding.gainLossPercent)}</span>
        )}
      </td>
      <td className="px-4 py-2.5 text-right whitespace-nowrap">
        <button
          type="button"
          onClick={onEdit}
          className="rounded px-2 py-1 text-xs text-muted transition-colors hover:bg-hover hover:text-ink"
        >
          Edit
        </button>
        <button
          type="button"
          onClick={onDelete}
          className="rounded px-2 py-1 text-xs text-muted transition-colors hover:bg-loss/15 hover:text-loss"
        >
          Remove
        </button>
      </td>
    </tr>
  )
}

/**
 * Editing needs the card's full price list to populate the printing select, which the
 * holding row doesn't carry. Fetching it here keeps the collection query lean.
 */
function EditHoldingDialog({ holding, onClose }: { holding: HoldingDto; onClose: () => void }) {
  const { data: card } = useCard(holding.cardId)
  if (!card) return null
  return <AddHoldingDialog card={card} existing={holding} onClose={onClose} />
}
