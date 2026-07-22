import { useMemo } from 'react'
import {
  CartesianGrid,
  Legend,
  Line,
  LineChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts'
import { useCardHistory } from '../../api/history'
import { CHART, axisDate, axisMoney, seriesColor } from './chartTheme'
import ChartTooltip from './ChartTooltip'
import { money, shortDate } from '../../lib/format'

/**
 * A card's observed price history, one line per printing.
 *
 * <p>Printings are charted separately rather than averaged: a 1st-edition holo and its
 * unlimited reprint are different markets, and a blended line would describe neither.
 */
export default function PriceHistoryChart({ cardId, days = 90 }: { cardId: string; days?: number }) {
  const { data, isLoading } = useCardHistory(cardId, days)

  // Recharts wants one row per x value with a key per series, so the per-printing
  // series are pivoted into date-keyed rows here.
  const { rows, series } = useMemo(() => {
    if (!data) return { rows: [], series: [] }
    const byDate = new Map<string, Record<string, number | string>>()
    for (const s of data.series) {
      for (const p of s.points) {
        if (p.value === null) continue
        const row = byDate.get(p.capturedOn) ?? { capturedOn: p.capturedOn }
        row[s.printingCode] = p.value
        byDate.set(p.capturedOn, row)
      }
    }
    return {
      rows: [...byDate.values()].sort((a, b) =>
        String(a.capturedOn).localeCompare(String(b.capturedOn)),
      ),
      series: data.series,
    }
  }, [data])

  if (isLoading) {
    return <ChartFrame title="Price history"><p className="text-sm text-faint">Loading…</p></ChartFrame>
  }

  const observed = data?.observedDays ?? 0

  // The honest empty state. Day one of a fresh install has no history at all, and
  // saying so beats an empty axis that looks like a bug.
  if (observed === 0) {
    return (
      <ChartFrame title="Price history">
        <p className="text-sm text-muted">
          No history recorded yet. Prices are captured once a night — the chart fills in
          from the first capture onward.
        </p>
      </ChartFrame>
    )
  }

  const currency = series[0]?.currency ?? 'USD'

  return (
    <ChartFrame
      title="Price history"
      subtitle={
        data?.firstObserved
          ? `${observed} ${observed === 1 ? 'day' : 'days'} observed since ${shortDate(data.firstObserved)}`
          : undefined
      }
    >
      {/* Two points make a line, and a line through two points looks as authoritative
          as one through two hundred. Say how thin it is instead of letting the shape
          imply a trend that isn't there. */}
      {observed < 7 && (
        <p className="mb-3 rounded-lg border border-edge bg-surface px-3 py-2 text-xs text-muted">
          Too little history to read a trend from. Direction only starts to mean something
          after a few weeks of captures.
        </p>
      )}

      <div className="h-56 w-full">
        <ResponsiveContainer width="100%" height="100%">
          <LineChart data={rows} margin={{ top: 4, right: 8, bottom: 0, left: 0 }}>
            <CartesianGrid stroke={CHART.grid} strokeDasharray="2 4" vertical={false} />
            <XAxis
              dataKey="capturedOn"
              tickFormatter={axisDate}
              tick={{ fill: CHART.tick, fontSize: 11 }}
              tickLine={false}
              axisLine={{ stroke: CHART.axis }}
              minTickGap={24}
            />
            <YAxis
              tickFormatter={(v: number) => axisMoney(v, currency)}
              tick={{ fill: CHART.tick, fontSize: 11 }}
              tickLine={false}
              axisLine={false}
              width={64}
              domain={['auto', 'auto']}
            />
            <Tooltip
              cursor={{ stroke: CHART.tick, strokeDasharray: '3 3' }}
              content={
                <ChartTooltip
                  labelFormatter={(l) => shortDate(String(l))}
                  valueFormatter={(v) => money(v, currency)}
                />
              }
            />
            {/* A legend is always present for two or more series, so identity never
                rests on colour alone. One series needs none — the title names it. */}
            {series.length > 1 && (
              <Legend
                wrapperStyle={{ fontSize: 11, color: CHART.tick }}
                iconType="plainline"
                iconSize={12}
              />
            )}
            {series.map((s, i) => (
              <Line
                key={s.printingCode}
                type="monotone"
                dataKey={s.printingCode}
                name={s.printingLabel}
                stroke={seriesColor(i)}
                strokeWidth={CHART.strokeWidth}
                dot={false}
                activeDot={{ r: CHART.activeDotRadius, strokeWidth: 2, stroke: CHART.surface }}
                connectNulls
                // No draw-on animation. It delays reading the shape, and when the
                // browser throttles rAF (background tab, reduced motion) the line can
                // stay frozen part-drawn — a chart that looks empty rather than late.
                isAnimationActive={false}
              />
            ))}
          </LineChart>
        </ResponsiveContainer>
      </div>
    </ChartFrame>
  )
}

function ChartFrame({
  title,
  subtitle,
  children,
}: {
  title: string
  subtitle?: string
  children: React.ReactNode
}) {
  return (
    <section className="rounded-xl border border-edge bg-raised p-4">
      <div className="mb-3">
        <h2 className="text-sm font-medium">{title}</h2>
        {subtitle && <p className="text-xs text-faint">{subtitle}</p>}
      </div>
      {children}
    </section>
  )
}
