import { describe, expect, it } from 'vitest';

import { formatPeso, parsePeso } from './money';

describe('formatPeso', () => {
  it('formats centavos as pesos', () => {
    expect(formatPeso(12345)).toBe('₱123.45');
    expect(formatPeso(150000000)).toBe('₱1,500,000.00');
    expect(formatPeso(5)).toBe('₱0.05');
    expect(formatPeso(-2000)).toBe('−₱20.00');
  });

  it('refuses non-integer amounts', () => {
    expect(() => formatPeso(1.5)).toThrow();
  });
});

describe('parsePeso', () => {
  it('reads what people type', () => {
    expect(parsePeso('1,234.5')).toBe(123450);
    expect(parsePeso('₱ 300')).toBe(30000);
    expect(parsePeso('0.01')).toBe(1);
  });

  it('rejects zero, negatives, extra decimals and words', () => {
    expect(parsePeso('0')).toBeNull();
    expect(parsePeso('-5')).toBeNull();
    expect(parsePeso('1.234')).toBeNull();
    expect(parsePeso('libre')).toBeNull();
  });
});
