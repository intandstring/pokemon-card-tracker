import {
  Area,
  AreaChart,
  CartesianGrid,
  Legend,
  Line,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts'
import { usePortfolioHistory } from '../../api/history'
import { CHART, SERIES_COLORS, axisDate, axisMoney } from './chartTheme'
import ChartTooltip from './ChartTooltip'
import { money, shortDate } from '../../lib/format'

/**
 * Collection value over time.
 *
 * <p>Cost basis is drawn as a dashed reference line rather than a second coloured
 * series: it is the line you are measuring against, not a competitor for attention.
 * Both are US dollars on one shared axis — a second y-scale would let any two shapes
 * be posed into whatever relationship the eye wanted to see.
 */
export default function PortfolioValueChart({ days = 90 }: { days?: number }) {
  const { data, isLoading } = usePortfolioHistory(days)

  if (isLoading || !data) return null

  if (data.observedDays === 0) {
    return (
      <section className="rounded-xl border border-edge bg-raised p-4">
        <h2 className="text-sm font-medium">Value over time</h2>
        <p className="mt-2 text-sm text-muted">
          Nothing recorded yet. Your collection's value is captured once a night, so this
          chart starts filling in from tomorrow.
        </p>
      </section>
    )
  }

  return (
    <section className="rounded-xl border border-edge bg-raised p-4">
      <div className="mb-3">
        <h2 className="text-sm font-medium">Value over time</h2>
        <p className="text-xs text-faint">
          {data.observedDays} {data.observedDays === 1 ? 'day' : 'days'} recorded
        </p>
      </div>

      {data.observedDays < 7 && (
        <p className="mb-3 rounded-lg border border-edge bg-surface px-3 py-2 text-xs text-muted">
          Only a few days recorded so far — the shape of this line doesn't mean much yet.
        </p>
      )}

      <div className="h-56 w-full">
        <ResponsiveContainer width="100%" height="100%">
          <AreaChart data={data.points} margin={{ top: 4, right: 8, bottom: 0, left: 0 }}>
            <defs>
              <linearGradient id="portfolioFill" x1="0" y1="0" x2="0" y2="1">
                <stop offset="0%" stopColor={SERIES_COLORS[0]} stopOpacity={0.28} />
                <stop offset="100%" stopColor={SERIES_COLORS[0]} stopOpacity={0.02} />
              </linearGradient>
            </defs>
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
              tickFormatter={(v: number) => axisMoney(v)}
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
                  valueFormatter={(v) => money(v)}
                />
              }
            />
            <Legend
              wrapperStyle={{ fontSize: 11, color: CHART.tick }}
              iconType="plainline"
              iconSize={12}
            />
            <Area
              type="monotone"
              dataKey="marketValue"
              name="Market value"
              stroke={SERIES_COLORS[0]}
              strokeWidth={CHART.strokeWidth}
              fill="url(#portfolioFill)"
              dot={false}
              activeDot={{ r: CHART.activeDotRadius, strokeWidth: 2, stroke: CHART.surface }}
              // See PriceHistoryChart: a throttled rAF leaves the draw-on animation
              // frozen part-way, which reads as an empty chart.
              isAnimationActive={false}
            />
            <Line
              type="monotone"
              dataKey="costBasis"
              name="Cost basis"
              stroke={CHART.reference}
              strokeWidth={1.5}
              strokeDasharray="4 4"
              dot={false}
              activeDot={{ r: CHART.activeDotRadius, strokeWidth: 2, stroke: CHART.surface }}
              isAnimationActive={false}
            />
          </AreaChart>
        </ResponsiveContainer>
      </div>
    </section>
  )
}
