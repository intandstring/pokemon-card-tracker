import { useEffect, useState } from 'react'
import { useAddHolding, useConditions, useUpdateHolding } from '../api/collection'
import type { HoldingDto } from '../api/types/collection'
import type { CardDetailDto, PriceDto } from '../api/types/catalog'
import { ApiError } from '../api/client'
import { money } from '../lib/format'

interface Props {
  card: CardDetailDto
  /** Present when editing rather than adding. */
  existing?: HoldingDto
  onClose: () => void
}

/**
 * Add or edit one lot. Printings come from the card's own TCGplayer rows, so the
 * collector can only pick a variant that actually exists — and sees what it is worth
 * while choosing.
 */
export default function AddHoldingDialog({ card, existing, onClose }: Props) {
  const { data: conditions } = useConditions()
  const addHolding = useAddHolding()
  const updateHolding = useUpdateHolding()

  const tcgPrices = card.prices.filter((p) => p.sourceCode === 'tcgplayer')
  const printingOptions: PriceDto[] = tcgPrices.length > 0 ? tcgPrices : card.prices

  const [printingCode, setPrintingCode] = useState(existing?.printingCode ?? '')
  const [conditionCode, setConditionCode] = useState(existing?.conditionCode ?? '')
  const [quantity, setQuantity] = useState(String(existing?.quantity ?? 1))
  const [acquiredPrice, setAcquiredPrice] = useState(existing?.acquiredPrice?.toString() ?? '')
  const [acquiredDate, setAcquiredDate] = useState(existing?.acquiredDate ?? '')
  const [notes, setNotes] = useState(existing?.notes ?? '')
  const [error, setError] = useState<string | null>(null)

  // Default the selects once the data they depend on arrives.
  useEffect(() => {
    if (!printingCode && printingOptions.length > 0) {
      setPrintingCode(printingOptions[0].printingCode)
    }
  }, [printingCode, printingOptions])

  useEffect(() => {
    if (!conditionCode && conditions) {
      setConditionCode((conditions.find((c) => c.isDefault) ?? conditions[0])?.code ?? '')
    }
  }, [conditionCode, conditions])

  const selectedPrinting = printingOptions.find((p) => p.printingCode === printingCode)
  const selectedCondition = conditions?.find((c) => c.code === conditionCode)
  const pending = addHolding.isPending || updateHolding.isPending

  const estimatedUnit =
    selectedPrinting?.valuation != null && selectedCondition
      ? selectedPrinting.valuation * selectedCondition.valueMultiplier
      : null

  async function submit(event: React.FormEvent) {
    event.preventDefault()
    setError(null)

    const parsedQuantity = Number(quantity)
    if (!Number.isInteger(parsedQuantity) || parsedQuantity < 1) {
      setError('Quantity must be a whole number of at least 1.')
      return
    }

    const request = {
      cardId: card.id,
      printingCode,
      conditionCode,
      quantity: parsedQuantity,
      // Blank stays null rather than becoming 0 — "I don't know what I paid" and
      // "it was free" are different, and conflating them fakes a 100% gain.
      acquiredPrice: acquiredPrice.trim() === '' ? null : Number(acquiredPrice),
      acquiredDate: acquiredDate === '' ? null : acquiredDate,
      notes: notes.trim() === '' ? null : notes.trim(),
    }

    try {
      if (existing) {
        await updateHolding.mutateAsync({ id: existing.id, request })
      } else {
        await addHolding.mutateAsync(request)
      }
      onClose()
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Could not save that holding.')
    }
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4"
      onClick={onClose}
    >
      <div
        className="max-h-full w-full max-w-lg overflow-y-auto rounded-xl border border-edge bg-raised p-5"
        onClick={(e) => e.stopPropagation()}
      >
        <h2 className="text-lg font-semibold">
          {existing ? 'Edit holding' : 'Add to collection'}
        </h2>
        <p className="mt-0.5 text-sm text-muted">
          {card.name} · {card.set.name}
          {card.number && ` · #${card.number}`}
        </p>

        <form onSubmit={submit} className="mt-4 flex flex-col gap-3">
          <label className="flex flex-col gap-1 text-sm">
            <span className="text-muted">Printing</span>
            <select
              value={printingCode}
              onChange={(e) => setPrintingCode(e.target.value)}
              required
              className="rounded-lg border border-edge bg-surface px-3 py-2 outline-none focus:border-accent/60"
            >
              {printingOptions.map((p) => (
                <option key={p.printingCode} value={p.printingCode}>
                  {p.printingLabel} — {money(p.valuation, p.currency)}
                </option>
              ))}
            </select>
          </label>

          <label className="flex flex-col gap-1 text-sm">
            <span className="text-muted">Condition</span>
            <select
              value={conditionCode}
              onChange={(e) => setConditionCode(e.target.value)}
              required
              className="rounded-lg border border-edge bg-surface px-3 py-2 outline-none focus:border-accent/60"
            >
              {conditions?.map((c) => (
                <option key={c.code} value={c.code}>
                  {c.label} ({c.abbreviation}) — {Math.round(c.valueMultiplier * 100)}% of NM
                </option>
              ))}
            </select>
          </label>

          <div className="grid grid-cols-2 gap-3">
            <label className="flex flex-col gap-1 text-sm">
              <span className="text-muted">Quantity</span>
              <input
                type="number"
                min={1}
                step={1}
                value={quantity}
                onChange={(e) => setQuantity(e.target.value)}
                required
                className="rounded-lg border border-edge bg-surface px-3 py-2 outline-none focus:border-accent/60"
              />
            </label>
            <label className="flex flex-col gap-1 text-sm">
              <span className="text-muted">Paid per copy (USD)</span>
              <input
                type="number"
                min={0}
                step="0.01"
                value={acquiredPrice}
                onChange={(e) => setAcquiredPrice(e.target.value)}
                placeholder="Leave blank if unknown"
                className="rounded-lg border border-edge bg-surface px-3 py-2 outline-none placeholder:text-faint focus:border-accent/60"
              />
            </label>
          </div>

          <label className="flex flex-col gap-1 text-sm">
            <span className="text-muted">Acquired on</span>
            <input
              type="date"
              value={acquiredDate}
              onChange={(e) => setAcquiredDate(e.target.value)}
              className="rounded-lg border border-edge bg-surface px-3 py-2 outline-none focus:border-accent/60"
            />
          </label>

          <label className="flex flex-col gap-1 text-sm">
            <span className="text-muted">Notes</span>
            <input
              type="text"
              value={notes}
              maxLength={500}
              onChange={(e) => setNotes(e.target.value)}
              placeholder="Graded, signed, traded for…"
              className="rounded-lg border border-edge bg-surface px-3 py-2 outline-none placeholder:text-faint focus:border-accent/60"
            />
          </label>

          {estimatedUnit !== null && (
            <p className="rounded-lg border border-edge bg-surface px-3 py-2 text-xs text-muted">
              Valued at <span className="text-ink tabular">{money(estimatedUnit)}</span> per copy —{' '}
              {money(selectedPrinting?.valuation)} Near Mint ×{' '}
              {Math.round((selectedCondition?.valueMultiplier ?? 1) * 100)}%.
            </p>
          )}

          {error && (
            <p className="rounded-lg border border-loss/40 bg-loss/10 px-3 py-2 text-xs text-loss">
              {error}
            </p>
          )}

          <div className="mt-1 flex justify-end gap-2">
            <button
              type="button"
              onClick={onClose}
              className="rounded-md border border-edge px-3 py-1.5 text-sm text-muted transition-colors hover:bg-hover hover:text-ink"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={pending}
              className="rounded-md bg-accent px-3 py-1.5 text-sm font-medium text-surface transition-opacity hover:opacity-90 disabled:opacity-50"
            >
              {pending ? 'Saving…' : existing ? 'Save changes' : 'Add'}
            </button>
          </div>
        </form>
      </div>
    </div>
  )
}
