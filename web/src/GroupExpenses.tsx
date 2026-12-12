import { useEffect, useState } from 'react';

import { api, ApiError, type Balances, type Expense, type Group } from './api';
import { formatDay } from './dates';
import { formatPeso } from './money';

function balanceText(centavos: number): string {
  if (centavos > 0) return `gets back ${formatPeso(centavos)}`;
  if (centavos < 0) return `owes ${formatPeso(-centavos)}`;
  return 'settled';
}

/** Who owes whom, and what the group spent. */
export function GroupExpenses({ group }: { group: Group }) {
  const [data, setData] = useState<{ expenses: Expense[]; balances: Balances } | null>(null);
  const [error, setError] = useState('');

  useEffect(() => {
    let current = true;
    Promise.all([api.listExpenses(group.id), api.getBalances(group.id)])
      .then(([expenses, balances]) => {
        if (current) setData({ expenses, balances });
      })
      .catch((e: unknown) => {
        if (current) setError(e instanceof ApiError ? e.message : "Couldn't load the expenses.");
      });
    return () => {
      current = false;
    };
  }, [group.id]);

  if (error) {
    return (
      <p role="alert" className="error">
        {error}
      </p>
    );
  }
  if (!data) return <p className="muted">Loading expenses…</p>;

  const { expenses, balances } = data;
  const nameOf = (id: number) => group.members.find((m) => m.id === id)?.name ?? 'Someone';

  if (expenses.length === 0) {
    return <p className="muted">No expenses yet.</p>;
  }
  return (
    <div className="expenses">
      <h3>Settle up</h3>
      {balances.payments.length ? (
        <ul className="lines" aria-label="Payments to settle up">
          {balances.payments.map((p) => (
            <li key={`${p.fromMemberId}-${p.toMemberId}`}>
              <span>
                <strong>{p.fromName}</strong> pays <strong>{p.toName}</strong>
              </span>
              <span className="amount">{formatPeso(p.amountCentavos)}</span>
            </li>
          ))}
        </ul>
      ) : (
        <p className="muted">Everyone is settled.</p>
      )}

      <h3>Balances</h3>
      <ul className="lines" aria-label="Balances">
        {balances.members.map((m) => (
          <li key={m.memberId}>
            <span>{m.name}</span>
            <span className="amount">{balanceText(m.balanceCentavos)}</span>
          </li>
        ))}
      </ul>

      <h3>Expenses</h3>
      <ul className="lines" aria-label="Expenses">
        {expenses.map((e) => (
          <li key={e.id}>
            <span>
              {e.description}
              <span className="detail">
                {nameOf(e.paidBy)} paid · {formatDay(e.spentOn)} · split with{' '}
                {e.shares.map((s) => nameOf(s.memberId)).join(', ')}
              </span>
            </span>
            <span className="amount">{formatPeso(e.amountCentavos)}</span>
          </li>
        ))}
      </ul>
    </div>
  );
}
