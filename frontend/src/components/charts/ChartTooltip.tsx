import { CHART } from './chartTheme'

interface Entry {
  name?: string
  value?: number | string
  color?: string
  dataKey?: string | number
}

/**
 * Shared crosshair tooltip. The colour swatch carries series identity; the text stays
 * in ink tokens, so a value is never legible only by its hue.
 */
export default function ChartTooltip({
  active,
  payload,
  label,
  labelFormatter,
  valueFormatter,
  emptyLabel = 'No data',
}: {
  active?: boolean
  payload?: Entry[]
  label?: string | number
  labelFormatter?: (label: string | number) => string
  valueFormatter?: (value: number, entry: Entry) => string
  emptyLabel?: string
}) {
  if (!active || !payload || payload.length === 0) return null

  const rows = payload.filter((e) => e.value !== undefined && e.value !== null)

  return (
    <div className="rounded-lg border border-edge bg-surface/95 px-3 py-2 text-xs shadow-lg backdrop-blur">
      <p className="mb-1 text-faint">
        {labelFormatter && label !== undefined ? labelFormatter(label) : label}
      </p>
      {rows.length === 0 ? (
        <p className="text-faint">{emptyLabel}</p>
      ) : (
        <ul className="flex flex-col gap-0.5">
          {rows.map((entry, i) => (
            <li key={`${entry.dataKey}-${i}`} className="flex items-center gap-2">
              <span
                aria-hidden
                className="size-2 shrink-0 rounded-full"
                style={{ background: entry.color ?? CHART.reference }}
              />
              <span className="text-muted">{entry.name}</span>
              <span className="ml-auto pl-3 text-ink tabular">
                {typeof entry.value === 'number' && valueFormatter
                  ? valueFormatter(entry.value, entry)
                  : String(entry.value)}
              </span>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}
