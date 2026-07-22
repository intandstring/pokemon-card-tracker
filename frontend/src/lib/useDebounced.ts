import { useEffect, useState } from 'react'

/**
 * Delays a value so typing in the search box doesn't fire a query per keystroke.
 * 300ms is long enough to swallow a burst of typing, short enough to feel live.
 */
export function useDebounced<T>(value: T, delayMs = 300): T {
  const [debounced, setDebounced] = useState(value)

  useEffect(() => {
    const timer = setTimeout(() => setDebounced(value), delayMs)
    return () => clearTimeout(timer)
  }, [value, delayMs])

  return debounced
}
