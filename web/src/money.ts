/**
 * Money helpers. Amounts are integer centavos, like the API (FR-01).
 */

/** 12345 → "₱123.45", -2000 → "−₱20.00". */
export function formatPeso(centavos: number): string {
  if (!Number.isSafeInteger(centavos))
    throw new Error(`Expected integer centavos, got ${centavos}`);
  const abs = Math.abs(centavos);
  const pesos = Math.floor(abs / 100).toLocaleString('en-PH');
  const cents = String(abs % 100).padStart(2, '0');
  return `${centavos < 0 ? '−' : ''}₱${pesos}.${cents}`;
}

/** 125050 → "1250.50", for an amount field. */
export function toPesoInput(centavos: number): string {
  return (centavos / 100).toFixed(2);
}

/** "1,234.5" → 123450. Returns null for anything that isn't a positive amount with ≤ 2 decimals. */
export function parsePeso(text: string): number | null {
  const cleaned = text.replace(/[₱,\s]/g, '');
  const match = /^(\d+)(?:\.(\d{1,2}))?$/.exec(cleaned);
  if (!match) return null;
  const centavos = Number(match[1]) * 100 + Number((match[2] ?? '').padEnd(2, '0'));
  return centavos > 0 && Number.isSafeInteger(centavos) ? centavos : null;
}
