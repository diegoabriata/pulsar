import { useEffect, useState, useCallback } from 'react'
import { fetchSignals } from './services/api'
import type { SignalRow } from './types'
import './App.css'

// ── helpers ──────────────────────────────────────────────────────────────────
type MarketFilter = 'ALL' | 'CRYPTO' | 'STOCK' | 'INDEX' | 'FOREX' | 'COMMODITY'
type BiasFilter   = 'ALL' | 'LONG' | 'SHORT'
type NavPage      = 'signals' | 'watchlist' | 'performance' | 'settings'

const MARKET_API: Record<MarketFilter, string | undefined> = {
  ALL: undefined, CRYPTO: 'CRYPTO', STOCK: 'STOCK',
  INDEX: 'INDEX', FOREX: 'FOREX', COMMODITY: 'COMMODITY',
}

function fmt(v: number, dp = 2) {
  return v.toLocaleString('en-US', { minimumFractionDigits: dp, maximumFractionDigits: dp })
}

function confColor(c: number) {
  if (c >= 80) return '#22c55e'
  if (c >= 65) return '#f59e0b'
  return '#ef4444'
}

function marketColor(m: string) {
  switch (m) {
    case 'CRYPTO':    return '#06b6d4'
    case 'STOCK':     return '#22c55e'
    case 'INDEX':     return '#3b82f6'
    case 'FOREX':     return '#f59e0b'
    case 'COMMODITY': return '#f97316'
    default:          return '#6b7280'
  }
}

function marketIcon(m: string) {
  switch (m) {
    case 'CRYPTO':    return '◈'
    case 'STOCK':     return '▣'
    case 'INDEX':     return '▦'
    case 'FOREX':     return '€'
    case 'COMMODITY': return '◉'
    default:          return '·'
  }
}

// ── KPI bar ───────────────────────────────────────────────────────────────────
function KpiCard({ label, value, sub, accent }: { label: string; value: string; sub: string; accent?: boolean }) {
  return (
    <div className="kpi-card">
      <div className="kpi-label">{label}</div>
      <div className={`kpi-value${accent ? ' kpi-accent' : ''}`}>{value}</div>
      <div className="kpi-sub">{sub}</div>
    </div>
  )
}

// ── confidence bar ────────────────────────────────────────────────────────────
function ConfBar({ value }: { value: number }) {
  const color = confColor(value)
  return (
    <div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
      <div style={{ width: 64, height: 5, background: '#1f2937', borderRadius: 3, overflow: 'hidden' }}>
        <div style={{ width: `${value}%`, height: '100%', background: color, borderRadius: 3 }} />
      </div>
      <span style={{ fontSize: 11, color, fontVariantNumeric: 'tabular-nums' }}>{value.toFixed(1)}</span>
    </div>
  )
}

// ── main ──────────────────────────────────────────────────────────────────────
export default function App() {
  const [rows, setRows]           = useState<SignalRow[]>([])
  const [loading, setLoading]     = useState(false)
  const [error, setError]         = useState<string | null>(null)
  const [market, setMarket]       = useState<MarketFilter>('ALL')
  const [bias, setBias]           = useState<BiasFilter>('ALL')
  const [minConf, setMinConf]     = useState(0)
  const [page, setPage]           = useState<NavPage>('signals')
  const [lastUpdate, setLastUpdate] = useState<Date | null>(null)

  const load = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const data = await fetchSignals(
        MARKET_API[market],
        bias === 'ALL' ? undefined : bias,
        minConf
      )
      setRows(data)
      setLastUpdate(new Date())
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : 'Error')
    } finally {
      setLoading(false)
    }
  }, [market, bias, minConf])

  useEffect(() => {
    load()
    const id = setInterval(load, 90_000)
    return () => clearInterval(id)
  }, [load])

  // derived KPIs
  const highConf   = rows.filter(r => r.confidence >= 75).length
  const closed7d   = rows.length
  const avgRR      = rows.length
    ? rows.reduce((a, r) => a + r.riskReward, 0) / rows.length
    : 0

  return (
    <div className="shell">

      {/* ── SIDEBAR ── */}
      <aside className="sidebar">
        <div className="sidebar-logo">
          <svg width="28" height="28" viewBox="0 0 28 28" fill="none">
            <circle cx="14" cy="14" r="13" stroke="#06b6d4" strokeWidth="2"/>
            <circle cx="14" cy="14" r="4" fill="#06b6d4"/>
            <circle cx="14" cy="14" r="8" stroke="#06b6d4" strokeWidth="1" strokeDasharray="2 2"/>
          </svg>
          <span className="sidebar-logo-text">PULSAR</span>
        </div>

        <nav className="sidebar-nav">
          <div className="sidebar-section">MARKETS</div>
          {(['signals', 'watchlist'] as NavPage[]).map(p => (
            <button
              key={p}
              className={`nav-item${page === p ? ' active' : ''}`}
              onClick={() => setPage(p)}
            >
              {p === 'signals'   && <span className="nav-icon">⚡</span>}
              {p === 'watchlist' && <span className="nav-icon">★</span>}
              <span className="nav-label">{p.charAt(0).toUpperCase() + p.slice(1)}</span>
              {p === 'signals' && rows.length > 0 && (
                <span className="nav-badge">{rows.length}</span>
              )}
            </button>
          ))}

          <div className="sidebar-section" style={{ marginTop: 16 }}>ANALYSIS</div>
          {(['performance', 'settings'] as NavPage[]).map(p => (
            <button
              key={p}
              className={`nav-item${page === p ? ' active' : ''}`}
              onClick={() => setPage(p)}
            >
              {p === 'performance' && <span className="nav-icon">▦</span>}
              {p === 'settings'    && <span className="nav-icon">⚙</span>}
              <span className="nav-label">{p.charAt(0).toUpperCase() + p.slice(1)}</span>
            </button>
          ))}
        </nav>

        <div className="sidebar-footer">
          <div className="live-dot" />
          <span style={{ fontSize: 11, color: '#6b7280' }}>
            {lastUpdate ? lastUpdate.toLocaleTimeString() : 'Connecting…'}
          </span>
        </div>
      </aside>

      {/* ── MAIN CONTENT ── */}
      <div className="content">

        {/* topbar */}
        <header className="topbar">
          <div className="topbar-title">
            <h1>Signal Table</h1>
            <p>Multi-asset confluence signals — stocks, forex, indices, commodities, crypto</p>
          </div>
          <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
            <div className="live-pill">
              <div className="live-dot" />
              LIVE
            </div>
          </div>
        </header>

        {/* KPIs */}
        <div className="kpi-row">
          <KpiCard label="ACTIVE SIGNALS"  value={String(rows.length)}   sub={`${highConf} high confidence`} />
          <KpiCard label="WIN RATE (7D)"   value="—"                     sub={`${closed7d} tracked`}        accent />
          <KpiCard label="AVG R/R"         value={avgRR ? avgRR.toFixed(1) + 'x' : '—'} sub="Target ≥ 1.8" />
        </div>

        {/* filters */}
        <div className="filter-row">
          {(['ALL','CRYPTO','FOREX','STOCK','INDEX','COMMODITY'] as MarketFilter[]).map(m => (
            <button key={m} className={`filter-btn${market === m ? ' active' : ''}`} onClick={() => setMarket(m)}>
              {m === 'ALL' ? 'All' : m.charAt(0) + m.slice(1).toLowerCase()}
            </button>
          ))}
          <div style={{ flex: 1 }} />
          {(['ALL','LONG','SHORT'] as BiasFilter[]).map(b => (
            <button key={b} className={`filter-btn bias-btn${bias === b ? ' active' : ''}${b === 'LONG' ? ' long' : b === 'SHORT' ? ' short' : ''}`}
              onClick={() => setBias(b)}>
              {b === 'ALL' ? 'All directions' : b === 'LONG' ? 'LONG only' : 'SHORT only'}
            </button>
          ))}
          <div style={{ display: 'flex', alignItems: 'center', gap: 6, marginLeft: 8 }}>
            <span style={{ fontSize: 11, color: '#6b7280' }}>Min conf</span>
            <input
              type="number" min={0} max={100} step={5} value={minConf}
              onChange={e => setMinConf(Number(e.target.value) || 0)}
              className="conf-input"
            />
          </div>
        </div>

        {/* table */}
        {page !== 'signals'
          ? (
            <div className="placeholder-page">
              <div className="placeholder-icon">
                {page === 'watchlist' ? '★' : page === 'performance' ? '▦' : '⚙'}
              </div>
              <h2>{page.charAt(0).toUpperCase() + page.slice(1)}</h2>
              <p>Coming soon</p>
            </div>
          )
          : (
            <div className="table-wrap">
              {loading && <div className="table-loading">Refreshing…</div>}
              {error   && <div className="table-error">⚠ {error}</div>}
              <table>
                <thead>
                  <tr>
                    <th>ASSET</th>
                    <th>TF</th>
                    <th>BIAS</th>
                    <th>ENTRY</th>
                    <th>SL</th>
                    <th>TP1</th>
                    <th>TP2</th>
                    <th>R/R</th>
                    <th>CONFIDENCE</th>
                    <th>RSI</th>
                    <th>VOL</th>
                    <th>SUMMARY</th>
                  </tr>
                </thead>
                <tbody>
                  {rows.map(r => {
                    const mc = marketColor(r.market)
                    return (
                      <tr key={r.id}>
                        <td>
                          <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                            <div className="asset-icon" style={{ background: mc + '22', color: mc }}>
                              {marketIcon(r.market)}
                            </div>
                            <div>
                              <div style={{ fontWeight: 600, fontSize: 13 }}>{r.asset}</div>
                              <div style={{ fontSize: 10, color: '#4b5563' }}>{r.market}</div>
                            </div>
                          </div>
                        </td>
                        <td><span className="tf-badge">{r.timeframe}</span></td>
                        <td>
                          <span className={`bias-badge ${r.bias === 'LONG' ? 'long' : r.bias === 'SHORT' ? 'short' : 'neutral'}`}>
                            {r.bias}
                          </span>
                        </td>
                        <td className="num">{fmt(r.entryPrice)}</td>
                        <td className="num red">{fmt(r.stopLoss)}</td>
                        <td className="num green">{fmt(r.takeProfit1)}</td>
                        <td className="num green">{fmt(r.takeProfit2)}</td>
                        <td className="num">{r.riskReward.toFixed(1)}x</td>
                        <td><ConfBar value={r.confidence} /></td>
                        <td className="num">{r.rsi.toFixed(1)}</td>
                        <td className="num">{r.volumeRatio.toFixed(2)}x</td>
                        <td className="summary-cell">{r.summary}</td>
                      </tr>
                    )
                  })}
                  {!loading && rows.length === 0 && (
                    <tr>
                      <td colSpan={12} className="empty-row">
                        No signals yet — crypto appears within ~90 seconds · Stocks only during market hours
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>
          )
        }
      </div>
    </div>
  )
}
