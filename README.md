# Pulsar

Pulsar is a work-in-progress multi-service trading signal engine for **crypto, stocks, indices, and forex**.
It pulls OHLCV candles from external providers, runs a multi-timeframe confluence engine, persists generated signals, and exposes them through a REST API and a React dashboard.

## Architecture

```text
┌─────────────────────────────────────────────────────┐
│                     pulsar-ui                       │
│       React + Vite + TypeScript · :15173            │
└──────────────────────┬──────────────────────────────┘
                       │ REST /api/signals/table
┌──────────────────────▼──────────────────────────────┐
│                    pulsar-signal                    │
│   Spring Boot 3 · Java 21 · PostgreSQL · Redis      │
│   ConfluenceEngine: RSI · MACD · EMA · ATR · MTF    │
└──────────────────────┬──────────────────────────────┘
                       │ REST /api/market/candle
┌──────────────────────▼──────────────────────────────┐
│                   pulsar-market                     │
│   Spring Boot 3 · TwelveData API · Binance API      │
│   Redis candle cache                                │
└─────────────────────────────────────────────────────┘
```

- **pulsar-market**  
  Wraps **TwelveData** and **Binance** HTTP APIs, normalizes OHLCV candles into a `CandleData` DTO, and caches responses in Redis through a JSON-based cache layer.

- **pulsar-signal**  
  Periodically fetches 15m and 4h candles for a universe of symbols, runs a confluence engine using RSI, MACD, EMA, ATR, and volume, and persists the resulting signals in PostgreSQL.

- **pulsar-ui**  
  A React + Vite single-page app that consumes `pulsar-signal` and renders a live table of signals with filters by market, direction, and minimum confidence.

## Signal Logic

Each symbol is analyzed on **two timeframes**:

- **15m** — entry scoring using RSI, MACD histogram, EMA 20/50 cross, ATR-aware structure, and volume ratio.
- **4h** — higher-timeframe trend filter used as a confirmation gate.

A weighted confluence score determines the LONG / SHORT bias:

| Indicator | Weight | Role |
|-----------|--------|------|
| RSI (14) | 20% | Momentum |
| MACD histogram | 20% | Momentum direction |
| EMA 20/50 | 20% | Trend structure |
| Volume ratio | 15% | Conviction filter |
| 4H trend | 25% | Higher-timeframe confirmation |

For valid setups, the engine computes:

- **Bias**: LONG or SHORT.
- **Entry**: based on the latest 15m price context.
- **Stop loss**: ATR and swing-structure aware.
- **Take profit levels**: TP1 and TP2 derived from risk/reward targets.
- **Confidence**: a 0–100 score based on confluence strength.
- **Summary**: a human-readable explanation of the setup.

## Tech Stack

| Layer | Technology |
|-------|------------|
| Frontend | React 18, Vite, TypeScript |
| Signal API | Spring Boot 3.2.5, Java 21, Spring Data JPA |
| Market data | Spring Boot 3.2.5, Java 21, Java HttpClient |
| Persistence | PostgreSQL 16 |
| Cache | Redis 7 |
| Infra | Docker Compose |

## Services Overview

### pulsar-market

Responsibilities:

- Exposes `GET /api/market/candle?symbol=...&tf=...`.
- Uses Binance for crypto pairs such as `BTCUSDT`.
- Falls back to TwelveData for stocks, indices, forex, and other supported symbols.
- Caches candle responses in Redis to reduce repeated external calls.

Main components:

- `MarketApplication`
- `CandleController`
- `BinanceCandleService`
- `TwelveDataCandleService`
- `RedisConfig`
- `MarketProperties`

### pulsar-signal

Responsibilities:

- Schedules signal generation cycles.
- Pulls candle data from `pulsar-market`.
- Computes indicators and weighted confluence.
- Persists signal rows in PostgreSQL.
- Exposes filtered signal data to the UI.
- Caches the latest batch in Redis for faster reads.

Main components:

- `SignalApplication`
- `SignalScheduler`
- `ConfluenceEngine`
- `Indicators`
- `SignalController`
- `SignalRow`
- `SignalRowRepository`
- `SignalProperties`
- `RedisConfig`
- `WebConfig`

### pulsar-ui

Responsibilities:

- Fetches signal data from the backend.
- Displays KPIs and a live signal table.
- Supports filtering by market, bias, and minimum confidence.
- Provides placeholder sections for future views like watchlist, performance, and settings.

Main frontend files:

- `src/App.tsx`
- `src/services/api.ts`
- `src/types.ts`
- `src/App.css`

## Project Structure

```text
pulsar/
├── docker-compose.yml
├── .env.example
├── README.md
├── pulsar-market/
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/main/
│       ├── java/com/pulsar/market/
│       │   ├── MarketApplication.java
│       │   ├── config/
│       │   ├── controller/
│       │   ├── dto/
│       │   └── service/
│       └── resources/
│           └── application.yml
├── pulsar-signal/
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/main/
│       ├── java/com/pulsar/signal/
│       │   ├── SignalApplication.java
│       │   ├── config/
│       │   ├── controller/
│       │   ├── engine/
│       │   ├── model/
│       │   └── repository/
│       └── resources/
│           └── application.yml
└── pulsar-ui/
    ├── Dockerfile
    ├── package.json
    └── src/
        ├── App.tsx
        ├── App.css
        ├── main.tsx
        ├── types.ts
        └── services/
```

## Supported Markets

| Market | Symbols |
|--------|---------|
| Crypto | BTC, ETH, SOL, BNB, XRP, DOGE, ADA, AVAX, LINK, DOT, MATIC, NEAR |
| Stocks | AAPL, NVDA, MSFT, TSLA, AMZN, META, GOOGL, AMD, NFLX, COIN, PLTR, MSTR |
| Indices | SPY, QQQ |
| Forex | EUR/USD, GBP/USD, USD/JPY, USD/CHF, XAU/USD |

## Local Setup

### 1. Create environment file

```bash
cp .env.example .env
```

Then edit `.env` and set your real TwelveData key:

```env
TWELVE_DATA_KEY=your_key_here
POSTGRES_DB=pulsar
POSTGRES_USER=pulsar
POSTGRES_PASSWORD=pulsar
COMPOSE_PROJECT_NAME=pulsar
```

### 2. Start the full stack

```bash
docker compose up --build
```

This starts:

- `postgres`
- `redis`
- `pulsar-market` on `http://localhost:8081`
- `pulsar-signal` on `http://localhost:8082`
- `pulsar-ui` on `http://localhost:15173`

### 3. Open the UI

Open:

```text
http://localhost:15173
```

## API Overview

### Market API

```http
GET /api/market/candle?symbol={SYMBOL}&tf={TF}
```

Example:

```bash
curl "http://localhost:8081/api/market/candle?symbol=BTCUSDT&tf=15m"
```

### Signal API

```http
GET /api/signals/table?market={MARKET}&bias={BIAS}&minConfidence={VALUE}
GET /api/signals/latest
```

Examples:

```bash
curl "http://localhost:8082/api/signals/latest"
curl "http://localhost:8082/api/signals/table?market=CRYPTO&bias=LONG&minConfidence=70"
```

## Project Status

Pulsar is a **functional prototype** focused on the engineering side of a multi-asset signal engine.

Implemented today:

- Multi-service architecture wired through Docker Compose.
- External candle ingestion from Binance and TwelveData.
- Redis-based candle caching.
- Scheduled signal generation.
- PostgreSQL persistence for signal rows.
- REST endpoints for signal consumption.
- React dashboard with live table and basic filters.

Currently incomplete or intentionally minimal:

- Watchlist, performance, and settings views are placeholders.
- The signal model is still experimental and under iteration.
- There is no execution layer, portfolio management, or broker integration.

## Known Limitations

- Depends on external APIs, so provider limits and outages can affect freshness.
- Stock and index signals are only meaningful during market hours.
- Signal quality has not been formally validated through production-grade backtesting.
- Configuration is optimized for development and demo usage, not for hardened production deployment.

## Disclaimer

This project is provided for **educational and research purposes only**.
It is **not financial advice** and should not be used to make live trading decisions with real capital.

## Development Approach

This project was built incrementally through hands-on implementation, debugging, refactoring, and integration across backend, data, cache, and frontend layers.

AI-assisted tools were used occasionally to compare approaches, unblock issues, and improve documentation, but the architecture, implementation decisions, and final integration work were carried out manually during development.
