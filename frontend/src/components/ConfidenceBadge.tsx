import clsx from 'clsx'
import type { Confidence } from '../api/types/signals'

/**
 * How much evidence sits behind a score.
 *
 * <p>Deliberately prominent. A composite of 90 built from one day of Cardmarket
 * averages and a composite of 90 built from six months of observations look identical,
 * and without this the board would appear most authoritative exactly when it knows
 * least. The tooltip spells out what the level actually means.
 */
const LEVELS: Record<Confidence, { label: string; title: string; className: string }> = {
  NONE: {
    label: 'no data',
    title: 'Nothing could be computed for this card yet.',
    className: 'border-edge text-faint',
  },
  VERY_LOW: {
    label: 'very low',
    title:
      'Most of the score is missing — only structural traits like set age and rarity could be assessed. Treat this as a placeholder, not a finding.',
    className: 'border-loss/40 bg-loss/10 text-loss',
  },
  LOW: {
    label: 'low',
    title:
      'Under a month of observed history. Momentum here leans on Cardmarket’s own averages rather than prices this app has watched.',
    className: 'border-accent/40 bg-accent/10 text-accent',
  },
  MODERATE: {
    label: 'moderate',
    title: 'A month or more of observed history — trends are starting to be readable.',
    className: 'border-edge bg-hover text-muted',
  },
  GOOD: {
    label: 'good',
    title: 'A quarter or more of observed history behind most of the score.',
    className: 'border-gain/40 bg-gain/10 text-gain',
  },
}

export default function ConfidenceBadge({
  confidence,
  observedDays,
}: {
  confidence: Confidence | null
  observedDays?: number
}) {
  const level = LEVELS[confidence ?? 'NONE']
  const title =
    observedDays === undefined
      ? level.title
      : `${level.title} (${observedDays} ${observedDays === 1 ? 'day' : 'days'} observed)`

  return (
    <span
      title={title}
      className={clsx(
        'rounded border px-1.5 py-0.5 text-[10px] font-medium tracking-wide uppercase',
        level.className,
      )}
    >
      {level.label}
    </span>
  )
}
