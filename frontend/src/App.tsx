import { NavLink, Navigate, Route, Routes } from 'react-router-dom'
import clsx from 'clsx'
import CardSearchPage from './pages/CardSearchPage'
import CardDetailPage from './pages/CardDetailPage'
import SyncStatusBadge from './components/SyncStatusBadge'

const NAV = [{ to: '/cards', label: 'Cards' }]

export default function App() {
  return (
    <div className="min-h-screen">
      <header className="sticky top-0 z-20 border-b border-edge bg-surface/85 backdrop-blur">
        <div className="mx-auto flex max-w-7xl items-center gap-6 px-5 py-3">
          <span className="text-sm font-semibold tracking-tight">
            Card<span className="text-accent">Ledger</span>
          </span>
          <nav className="flex gap-1">
            {NAV.map((item) => (
              <NavLink
                key={item.to}
                to={item.to}
                className={({ isActive }) =>
                  clsx(
                    'rounded-md px-3 py-1.5 text-sm transition-colors',
                    isActive ? 'bg-hover text-ink' : 'text-muted hover:bg-raised hover:text-ink',
                  )
                }
              >
                {item.label}
              </NavLink>
            ))}
          </nav>
          <div className="ml-auto">
            <SyncStatusBadge />
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-7xl px-5 py-6">
        <Routes>
          <Route path="/" element={<Navigate to="/cards" replace />} />
          <Route path="/cards" element={<CardSearchPage />} />
          <Route path="/cards/:id" element={<CardDetailPage />} />
          <Route path="*" element={<p className="text-muted">Nothing here.</p>} />
        </Routes>
      </main>
    </div>
  )
}
