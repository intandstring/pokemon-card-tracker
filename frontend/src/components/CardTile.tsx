import { Link } from 'react-router-dom'
import type { CardSummaryDto } from '../api/types/catalog'
import { money, monthYear } from '../lib/format'

export default function CardTile({ card }: { card: CardSummaryDto }) {
  return (
    <Link
      to={`/cards/${card.id}`}
      className="group flex flex-col overflow-hidden rounded-xl border border-edge bg-raised transition-colors hover:border-accent/50 hover:bg-hover"
    >
      <div className="aspect-[245/342] overflow-hidden bg-surface">
        {card.imageSmall ? (
          <img
            src={card.imageSmall}
            alt={card.name}
            loading="lazy"
            className="size-full object-cover transition-transform duration-200 group-hover:scale-[1.03]"
          />
        ) : (
          <div className="flex size-full items-center justify-center text-xs text-faint">No image</div>
        )}
      </div>

      <div className="flex flex-1 flex-col gap-1 p-3">
        <p className="truncate text-sm font-medium" title={card.name}>
          {card.name}
        </p>
        <p className="truncate text-xs text-faint" title={`${card.setName} · ${monthYear(card.setReleaseDate)}`}>
          {card.setName}
          {card.number && ` · #${card.number}`}
        </p>
        <p className="mt-auto pt-1 text-sm tabular">
          {card.topMarketPrice === null ? (
            <span className="text-faint">Unpriced</span>
          ) : (
            <span className="text-ink">{money(card.topMarketPrice)}</span>
          )}
        </p>
      </div>
    </Link>
  )
}
