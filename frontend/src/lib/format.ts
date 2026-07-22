const formatters = new Map<string, Intl.NumberFormat>()

function formatterFor(currency: string): Intl.NumberFormat {
  let formatter = formatters.get(currency)
  if (!formatter) {
    formatter = new Intl.NumberFormat('en-US', { style: 'currency', currency })
    formatters.set(currency, formatter)
  }
  return formatter
}

/**
 * Money, or an em dash when there is no figure. The dash matters: a card with no
 * price is genuinely different from one worth $0.00, and showing zero would quietly
 * misrepresent the collection's value.
 */
export function money(value: number | null | undefined, currency = 'USD'): string {
  if (value === null || value === undefined) return '—'
  return formatterFor(currency).format(value)
}

export function percent(value: number | null | undefined, digits = 1): string {
  if (value === null || value === undefined) return '—'
  return `${value >= 0 ? '+' : ''}${value.toFixed(digits)}%`
}

/** "2024-03-22" -> "Mar 2024". Day precision is noise for release dates. */
export function monthYear(iso: string | null | undefined): string {
  if (!iso) return '—'
  const date = new Date(iso)
  if (Number.isNaN(date.getTime())) return '—'
  return date.toLocaleDateString('en-US', { month: 'short', year: 'numeric' })
}

export function shortDate(iso: string | null | undefined): string {
  if (!iso) return '—'
  const date = new Date(iso)
  if (Number.isNaN(date.getTime())) return '—'
  return date.toLocaleDateString('en-US', { month: 'short', day: 'numeric', year: 'numeric' })
}
