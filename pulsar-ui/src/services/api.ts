import type { SignalRow } from '../types';

const BASE = '/api';

export async function fetchSignals(
  market?: string,
  bias?: string,
  minConfidence = 0
): Promise<SignalRow[]> {
  const params = new URLSearchParams();
  if (market) params.set('market', market);
  if (bias) params.set('bias', bias);
  params.set('minConfidence', String(minConfidence));
  const res = await fetch(`${BASE}/signals/table?${params}`);
  if (!res.ok) throw new Error(`HTTP ${res.status}`);
  return res.json();
}
