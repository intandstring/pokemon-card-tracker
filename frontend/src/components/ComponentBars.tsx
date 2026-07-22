import type { ComponentBreakdownDto } from '../api/types/signals'

/**
 * The score's working, shown rather than summarised.
 *
 * <p>A component that could not be computed renders as an explicit "not enough data"
 * row, not as an empty bar — an empty bar reads as "scored zero", which is the one
 * misreading this whole design is built to prevent.
 */
export default function ComponentBars({ components }: { components: ComponentBreakdownDto[] }) {
  return (
    <ul className="flex flex-col gap-1.5">
      {components.map((c) => (
        <li key={c.code} className="grid grid-cols-[7rem_1fr_2.5rem] items-center gap-2 text-xs">
          <span className="truncate text-muted" title={`${c.label} · weight ${c.weight}`}>
            {c.label}
          </span>

          {c.score === null ? (
            <span className="text-faint italic">{c.explanation}</span>
          ) : (
            <span
              className="h-1.5 overflow-hidden rounded-full bg-surface"
              title={c.explanation}
              role="img"
              aria-label={`${c.label}: ${Math.round(c.score)} out of 100. ${c.explanation}`}
            >
              <span
                className="block h-full rounded-full bg-accent"
                style={{ width: `${Math.max(2, c.score)}%` }}
              />
            </span>
          )}

          <span className="text-right tabular text-faint">
            {c.score === null ? '—' : Math.round(c.score)}
          </span>
        </li>
      ))}
    </ul>
  )
}
