import { NavLink, Navigate, Route, Routes } from 'react-router-dom'
import clsx from 'clsx'
import CardSearchPage from './pages/CardSearchPage'
import CardDetailPage from './pages/CardDetailPage'
import CollectionPage from './pages/CollectionPage'
import OpportunitiesPage from './pages/OpportunitiesPage'
import WatchlistPage from './pages/WatchlistPage'
import SyncStatusBadge from './components/SyncStatusBadge'

const NAV = [
  { to: '/collection', label: 'Collection' },
  { to: '/opportunities', label: 'Worth a look' },
  { to: '/watchlist', label: 'Watchlist' },
  { to: '/cards', label: 'Cards' },
]

export default function App() {
  return (
    <div className="min-h-screen">
      <header className="sticky top-0 z-20 border-b border-edge bg-surface/85 backdrop-blur">
        {/* Wraps rather than overflowing: below ~300px the logo, nav and sync control
            cannot share a line, and a sideways-scrolling page is worse than two rows. */}
        <div className="mx-auto flex max-w-7xl flex-wrap items-center gap-x-4 gap-y-2 px-5 py-3 sm:gap-x-6">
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
          <Route path="/" element={<Navigate to="/collection" replace />} />
          <Route path="/collection" element={<CollectionPage />} />
          <Route path="/opportunities" element={<OpportunitiesPage />} />
          <Route path="/watchlist" element={<WatchlistPage />} />
          <Route path="/cards" element={<CardSearchPage />} />
          <Route path="/cards/:id" element={<CardDetailPage />} />
          <Route path="*" element={<p className="text-muted">Nothing here.</p>} />
        </Routes>
      </main>
    </div>
  )
}
