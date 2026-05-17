# Pulsar v4

> **Real-time multi-asset trading signal platform** — stocks, forex, indices & crypto.  
> Built with Spring Boot 3.2, React 18, PostgreSQL, Redis and Docker Compose.

![Java](https://img.shields.io/badge/Java-21-orange?logo=openjdk)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.2.5-6db33f?logo=springboot)
![React](https://img.shields.io/badge/React-18-61dafb?logo=react)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ed?logo=docker)
![License](https://img.shields.io/badge/license-MIT-blue)

---

## Overview

Pulsar v4 is a self-hosted signal engine that analyses **31 financial instruments** every 90 seconds using a multi-timeframe confluence strategy (15m + 4h). It generates LONG/SHORT signals with entry price, stop-loss, take-profit levels, risk/reward ratio and a confidence score derived from RSI, MACD, EMA crossovers, volume and trend alignment.

### Key Features

- **Multi-asset coverage** — 9 cryptos, 12 stocks, 4 forex pairs, 2 indices
- **Confluence engine** — 5-factor weighted scoring (RSI, MACD, EMA, Volume, MTF trend)
- **Real-time UI** — auto-refreshing signal table with filters by market, bias and confidence
- **Redis cache** — latest signals served from memory, fallback to PostgreSQL
- **Dockerised** — full stack runs with a single `docker compose up`

---

## Architecture

```
┌──────────────┐     HTTP      ┌──────────────────┐     Binance API
│  pulsar-ui   │◄─────────────►│  pulsar-signal   │◄───────────────
│  React/Nginx │               │  Spring Boot 8082 │
│  Port 15173  │               └────────┬─────────┘    TwelveData API
└──────────────┘                        │◄───────────────────────────
                                        │
                                ┌───────▼──────────┐
                                │  pulsar-market   │
                                │  Spring Boot 8081 │
                                └───────┬──────────┘
                                        │
                        ┌───────────────┼───────────────┐
                        │               │               │
                ┌───────▼──────┐  ┌─────▼──────┐  ┌────▼─────┐
                │  PostgreSQL  │  │   Redis    │  │  (future)│
                │  Port 5432   │  │  Port 6379 │  │          │
                └──────────────┘  └────────────┘  └──────────┘
```

### Services

| Service | Tech | Port | Responsibility |
|---------|------|------|----------------|
| `pulsar-signal` | Spring Boot 3.2 / Java 21 | 8082 | Confluence engine, scheduler, REST API |
| `pulsar-market` | Spring Boot 3.2 / Java 21 | 8081 | Market data proxy (Binance + TwelveData) |
| `pulsar-ui` | React 18 + Vite + Nginx | 15173 | Dashboard frontend |
| `postgres` | PostgreSQL 16 | 5432 | Signal persistence |
| `redis` | Redis 7.4 | 6379 | Latest signals cache |

---

## Getting Started

### Prerequisites

- [Docker Desktop](https://www.docker.com/products/docker-desktop/) 4.x+
- A free [TwelveData API key](https://twelvedata.com/pricing) (for stocks, forex & indices)

### Quick Start

```bash
# 1. Clone the repository
git clone https://github.com/your-username/pulsar-v4.git
cd pulsar-v4

# 2. Set your TwelveData API key
echo "TWELVE_DATA_KEY=your_key_here" > .env

# 3. Start the full stack
docker compose up

# 4. Open the dashboard
open http://localhost:15173
```

> **Crypto signals work without a TwelveData key** — they use the free Binance public API.  
> Stocks, forex and indices require a valid key (free tier: 800 credits/day, 8 credits/min).

---

## Configuration

All configuration lives in `.env` at the project root. Copy `.env.example` and fill in your values:

```bash
cp .env.example .env
```

| Variable | Default | Description |
|----------|---------|-------------|
| `TWELVE_DATA_KEY` | `demo` | TwelveData API key — get one free at twelvedata.com |
| `POSTGRES_DB` | `pulsar` | PostgreSQL database name |
| `POSTGRES_USER` | `pulsar` | PostgreSQL user |
| `POSTGRES_PASSWORD` | `pulsar` | PostgreSQL password |

### Signal Parameters

Editable in `pulsar-signal/src/main/resources/application.yml`:

```yaml
pulsar:
  signal:
    schedule-ms: 90000        # Analysis cycle interval (ms)
    cryptos:  [BTCUSDT, ETHUSDT, SOLUSDT, ...]
    stocks:   [AAPL, NVDA, MSFT, TSLA, ...]
    indices:  [QQQ, SPY]
    forex:    [EUR/USD, GBP/USD, USD/JPY, GBP/JPY]
```

---

## Signal Engine

### How It Works

Each cycle, the engine analyses every symbol in parallel (thread pool of 10) across two timeframes:

1. **15-minute candles** — entry timing (RSI, MACD, EMA20/50, ATR, Volume)
2. **4-hour candles** — trend confirmation (EMA20/50 alignment, RSI, MACD)

A signal is only generated when both timeframes agree (MTF confluence check).

### Scoring Formula

```
score = (RSI × 0.20) + (MACD × 0.20) + (EMA × 0.20) + (Volume × 0.15) + (MTF × 0.25)
```

| Factor | Weight | Bullish condition | Bearish condition |
|--------|--------|-------------------|-------------------|
| RSI | 20% | RSI < 35 | RSI > 65 |
| MACD Histogram | 20% | Histogram > 0 | Histogram < 0 |
| EMA Cross | 20% | EMA20 > EMA50 | EMA20 < EMA50 |
| Volume | 15% | Ratio > 1.3× avg | Ratio < 0.7× avg |
| MTF (4H trend) | 25% | 4H uptrend aligned | 4H downtrend aligned |

Signals below `|score| < 0.25` or with neutral MTF (`|mtfScore| < 0.5`) are discarded.

### Risk Management

- **Stop-loss**: `max(ATR × 1.2, swing low/high distance)`, minimum 0.2% of price
- **Take Profit 1**: SL distance × 1.5
- **Take Profit 2**: SL distance × 2.5
- **Risk/Reward**: fixed 2.5R

---

## Market Data

### Routing Logic

| Symbol type | Data source | Notes |
|-------------|-------------|-------|
| Ends in `USDT` | Binance (free, no key) | BTC, ETH, SOL, BNB, etc. |
| Stocks, indices, forex | TwelveData | Requires API key |

### Rate Limiting (TwelveData Free Tier)

The free tier allows **8 credits/minute**. With 20+ non-crypto symbols × 2 timeframes = ~40 calls/cycle, the engine will hit the rate limit if all requests fire simultaneously. This is a **known issue** — a token-bucket rate limiter is planned for the next release.

**Workaround**: Reduce the symbol list in `application.yml` to ≤4 non-crypto symbols on the free tier, or upgrade to a paid TwelveData plan.

---

## API Reference

### `pulsar-signal` — Port 8082

#### `GET /api/signals/table`

Returns the latest signals with optional filters.

| Parameter | Type | Default | Description |
|-----------|------|---------|-------------|
| `market` | string | — | Filter by `CRYPTO`, `STOCK`, `INDEX`, `FOREX` |
| `bias` | string | — | Filter by `LONG` or `SHORT` |
| `minConfidence` | double | `0` | Minimum confidence score (0–100) |

**Response** — array of `SignalRow`:

```json
[
  {
    "id": "uuid",
    "asset": "BTCUSDT",
    "market": "CRYPTO",
    "timeframe": "15m",
    "bias": "LONG",
    "entryPrice": 103500.0,
    "stopLoss": 101200.0,
    "takeProfit1": 106950.0,
    "takeProfit2": 109250.0,
    "riskReward": 2.5,
    "confidence": 72.4,
    "rsi": 38.2,
    "macdHist": 0.000123,
    "ema20": 103100.0,
    "ema50": 101800.0,
    "atr": 1920.0,
    "volumeRatio": 1.42,
    "summary": "RSI oversold(38.2) · MACD bullish · 4H uptrend · vol x1.4",
    "generatedAt": "2026-05-17T09:57:10Z"
  }
]
```

#### `GET /api/signals/latest`

Returns the most recent cycle's signals from Redis (falls back to PostgreSQL).

---

### `pulsar-market` — Port 8081

#### `GET /api/market/candle`

| Parameter | Type | Default | Description |
|-----------|------|---------|-------------|
| `symbol` | string | — | e.g. `BTCUSDT`, `AAPL`, `EUR/USD` |
| `tf` | string | `15m` | Timeframe: `5m`, `15m`, `1h`, `4h` |

---

## Project Structure

```
pulsar-v4/
├── pulsar-signal/                  # Signal engine (Spring Boot)
│   └── src/main/java/com/pulsar/signal/
│       ├── config/
│       │   ├── RedisConfig.java    # Redis template + ObjectMapper bean
│       │   ├── SignalProperties.java  # @ConfigurationProperties
│       │   └── WebConfig.java      # CORS configuration
│       ├── controller/
│       │   └── SignalController.java  # REST endpoints
│       ├── engine/
│       │   ├── ConfluenceEngine.java  # Core analysis logic
│       │   ├── Indicators.java     # RSI, MACD, EMA, ATR, Volume
│       │   └── SignalScheduler.java   # @Scheduled cycle runner
│       ├── model/
│       │   └── SignalRow.java      # JPA entity
│       └── repository/
│           └── SignalRowRepository.java
│
├── pulsar-market/                  # Market data proxy (Spring Boot)
│   └── src/main/java/com/pulsar/market/
│       ├── config/
│       │   └── MarketProperties.java  # API keys config
│       ├── controller/
│       │   └── CandleController.java  # Routing: Binance vs TwelveData
│       ├── dto/
│       │   └── CandleData.java
│       └── service/
│           ├── BinanceCandleService.java
│           └── TwelveDataCandleService.java
│
├── pulsar-ui/                      # React dashboard (Vite + Nginx)
│   └── src/
│       ├── App.tsx                 # Main dashboard component
│       ├── types.ts                # SignalRow TypeScript interface
│       └── services/
│           └── api.ts              # fetchSignals() API client
│
├── docker-compose.yml
├── .env.example
└── README.md
```

---

## Known Issues & Roadmap

### Current Known Issues

| Issue | Impact | Status |
|-------|--------|--------|
| TwelveData rate limit exceeded on free tier | Stocks/forex signals incomplete per cycle | Planned fix: token-bucket rate limiter |
| `XAUUSDT` → Binance returns HTTP 400 | Gold signal never generated | Fix: route `XAU/USD` to TwelveData |
| `ObjectMapper` instantiated 3× | Minor memory waste | Refactor: single `@Bean` |
| `ExecutorService` created per cycle | Potential resource leak | Refactor: inject as field + `@PreDestroy` |
| Filter applied in-memory (not in DB query) | Performance at scale | Refactor: `JPA Specification` |

### Roadmap

- [ ] Rate limiter for TwelveData (token bucket, configurable credits/min)
- [ ] Dedicated `SignalService` layer (decouple Redis/DB logic from controller)
- [ ] DB-level filtering via `JPA Specification`
- [ ] CI/CD pipeline (GitHub Actions)
- [ ] Docker multi-stage build optimisation
- [ ] Health check endpoints (`/actuator/health`)
- [ ] Alert system (email/Telegram on high-confidence signals)
- [ ] Backtesting module

---

## Development

### Running Without Docker

**Backend (requires Java 21 + Maven):**

```bash
# Start dependencies only
docker compose up postgres redis -d

# Run pulsar-market
cd pulsar-market
./mvnw spring-boot:run

# Run pulsar-signal (in another terminal)
cd pulsar-signal
./mvnw spring-boot:run
```

**Frontend (requires Node 20+):**

```bash
cd pulsar-ui
npm install
npm run dev
# → http://localhost:5173
```

### Build JARs

```bash
cd pulsar-signal && ./mvnw clean package -DskipTests
cd pulsar-market && ./mvnw clean package -DskipTests
```

---

## Tech Stack

| Layer | Technology |
|-------|-----------|
| Backend language | Java 21 (LTS) |
| Backend framework | Spring Boot 3.2.5 |
| ORM | Spring Data JPA + Hibernate 6.4 |
| Cache | Spring Cache + Redis |
| HTTP client | Java 21 `HttpClient` (no extra dependency) |
| Database | PostgreSQL 16 |
| Frontend | React 18 + TypeScript + Vite |
| Serving | Nginx 1.31 (Alpine) |
| Containerisation | Docker Compose v2 |
| Market data | Binance Public API + TwelveData REST API |

---

## License

MIT — see [LICENSE](LICENSE) for details.

---

## Disclaimer

Pulsar is a **personal/educational project**. The signals it generates are **not financial advice**. Always do your own research before making any trading or investment decisions.
