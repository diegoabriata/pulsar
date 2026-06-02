# Pulsar — Multi-Asset Signal Engine

Real-time trading signal generator for crypto, stocks, forex, and indices.
Performs multi-timeframe technical confluence analysis across 31 symbols every 6 minutes.

## Architecture

```
┌─────────────────────────────────────────────────────┐
│                     pulsar-ui                        │
│              React + Vite  :15173                    │
└──────────────────────┬──────────────────────────────┘
                       │ REST /api/signals
┌──────────────────────▼──────────────────────────────┐
│                  pulsar-signal                       │
│   Spring Boot :8082 · PostgreSQL · Redis            │
│   ConfluenceEngine: RSI · MACD · EMA · ATR · MTF   │
└──────────────────────┬──────────────────────────────┘
                       │ REST /api/market/candle
┌──────────────────────▼──────────────────────────────┐
│                  pulsar-market                       │
│   Spring Boot :8081 · TwelveData API · Binance API  │
│   Redis candle cache                                 │
└─────────────────────────────────────────────────────┘
```

## Signal Logic

Each symbol is analyzed on two timeframes simultaneously:

- **15m** — entry scoring: RSI, MACD histogram, EMA20/50 cross, volume ratio
- **4h** — trend filter: bull/bear confirmation gate (must pass to generate a signal)

A weighted confluence score determines the LONG / SHORT bias.
SL and TP levels are calculated from ATR + swing structure.

| Indicator | Weight | Role |
|-----------|--------|------|
| RSI (14)  | 20%    | Momentum |
| MACD hist | 20%    | Momentum direction |
| EMA 20/50 | 20%    | Trend structure |
| Volume ratio | 15% | Conviction filter |
| 4H trend  | 25%    | Higher-timeframe confirmation |

## Stack

| Layer       | Technology                          |
|-------------|-------------------------------------|
| Frontend    | React 18, Vite, TypeScript          |
| Signal API  | Spring Boot 3, Java 21              |
| Market data | Spring Boot 3, TwelveData, Binance  |
| Cache       | Redis 7                             |
| Persistence | PostgreSQL 16                       |
| Infra       | Docker Compose                      |

## Setup

```bash
# 1. Add your TwelveData API key
echo "TWELVE_DATA_KEY=your_key_here" > .env

# 2. Start all services
docker compose up --build

# 3. Open the UI
open http://localhost:15173
```

## Supported Markets

| Market  | Symbols |
|---------|---------|
| Crypto  | BTC, ETH, SOL, BNB, XRP, DOGE, ADA, AVAX, LINK, DOT, MATIC, NEAR |
| Stocks  | AAPL, NVDA, MSFT, TSLA, AMZN, META, GOOGL, AMD, NFLX, COIN, PLTR, MSTR |
| Indices | SPY, QQQ |
| Forex   | EUR/USD, GBP/USD, USD/JPY, USD/CHF, XAU/USD |
