import { Suspense, lazy } from 'react'

/**
 * Charts are loaded on demand.
 *
 * Recharts is ~390 kB of the bundle — more than the rest of the app combined. Behind
 * a lazy boundary it becomes its own chunk, so the card grid and the collection table
 * render without waiting for a charting library the page may never draw.
 */
const PriceHistoryChartImpl = lazy(() => import('./PriceHistoryChart'))
const PortfolioValueChartImpl = lazy(() => import('./PortfolioValueChart'))

/** Reserves the chart's height so its arrival doesn't shove the page around. */
function ChartFallback() {
  return (
    <div className="h-72 animate-pulse rounded-xl border border-edge bg-raised" aria-hidden />
  )
}

export function PriceHistoryChart(props: { cardId: string; days?: number }) {
  return (
    <Suspense fallback={<ChartFallback />}>
      <PriceHistoryChartImpl {...props} />
    </Suspense>
  )
}

export function PortfolioValueChart(props: { days?: number }) {
  return (
    <Suspense fallback={<ChartFallback />}>
      <PortfolioValueChartImpl {...props} />
    </Suspense>
  )
}
