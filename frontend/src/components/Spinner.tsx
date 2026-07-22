export default function Spinner({ label = 'Loading…' }: { label?: string }) {
  return (
    <div className="flex items-center gap-2 py-8 text-sm text-faint">
      <span className="size-3 animate-spin rounded-full border-2 border-edge border-t-accent" />
      {label}
    </div>
  )
}
