export interface SignalRow {
  id: string;
  asset: string;
  market: string;
  timeframe: string;
  bias: string;
  entryPrice: number;
  stopLoss: number;
  takeProfit1: number;
  takeProfit2: number;
  riskReward: number;
  confidence: number;
  confluence: number;
  rsi: number;
  macdHist: number;
  ema20: number;
  ema50: number;
  atr: number;
  volumeRatio: number;
  summary: string;
  generatedAt: string;
}
