import { useEffect, useRef, useState } from 'react';

import { api, ApiError, type Balances, type Expense, type Group, type Payment } from './api';
import { formatDay } from './dates';
import { ExpenseForm } from './ExpenseForm';
import { ExpenseList } from './ExpenseList';
import { formatPeso } from './money';
import { SettleUp } from './SettleUp';

function balanceText(centavos: number): string {
  if (centavos > 0) return `gets back ${formatPeso(centavos)}`;
  if (centavos < 0) return `owes ${formatPeso(-centavos)}`;
  return 'settled';
}

/** Who owes whom, and what the group spent. */
export function GroupExpenses({ group }: { group: Group }) {
  const [data, setData] = useState<{
    expenses: Expense[];
    balances: Balances;
    payments: Payment[];
  } | null>(null);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');
  const [undoError, setUndoError] = useState('');
  const [undoing, setUndoing] = useState(false);
  // Goes up after a change, to load the new balances.
  const [version, setVersion] = useState(0);
  // Names too, so a renamed person shows up in the balances.
  const people = group.members.map((m) => `${m.id}:${m.name}`).join();
  const status = useRef<HTMLParagraphElement>(null);

  useEffect(() => {
    let current = true;
    Promise.all([api.listExpenses(group.id), api.getBalances(group.id), api.listPayments(group.id)])
      .then(([expenses, balances, payments]) => {
        if (!current) return;
        setData({ expenses, balances, payments });
        setError('');
      })
      .catch((e: unknown) => {
        if (current) setError(e instanceof ApiError ? e.message : "Couldn't load the expenses.");
      });
    return () => {
      current = false;
    };
  }, [group.id, people, version]);

  if (error) {
    return (
      <div className="actions">
        <p role="alert" className="error">
          {error}
        </p>
        <button type="button" onClick={() => setVersion((v) => v + 1)}>
          Try again
        </button>
      </div>
    );
  }
  if (!data) return <p className="muted">Loading expenses…</p>;

  const { expenses, balances, payments } = data;
  const nameOf = (id: number) => group.members.find((m) => m.id === id)?.name ?? 'Someone';

  function changed(text: string) {
    setMessage(text);
    setUndoError('');
    setVersion((v) => v + 1);
  }

  async function undo(payment: Payment) {
    setUndoing(true);
    setUndoError('');
    try {
      await api.undoPayment(group.id, payment.id);
      const { fromMemberId, toMemberId, amountCentavos } = payment;
      changed(
        `Undone: ${nameOf(fromMemberId)} paying ${nameOf(toMemberId)} ${formatPeso(amountCentavos)}.`,
      );
    } catch (e) {
      setUndoError(e instanceof ApiError ? e.message : "Couldn't undo the payment.");
    } finally {
      setUndoing(false);
    }
  }

  const form = (
    <>
      <ExpenseForm
        group={group}
        onSaved={(expense) =>
          changed(`Added ${expense.description}, ${formatPeso(expense.amountCentavos)}.`)
        }
      />
      <p ref={status} tabIndex={-1} aria-live="polite" className="added">
        {message}
      </p>
    </>
  );

  if (expenses.length === 0 && payments.length === 0) {
    return (
      <div className="expenses">
        {form}
        <p className="muted">No expenses yet.</p>
      </div>
    );
  }
  return (
    <div className="expenses">
      {form}
      <SettleUp groupId={group.id} payments={balances.payments} onRecorded={changed} />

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
      <ExpenseList
        group={group}
        expenses={expenses}
        onChanged={changed}
        onDeleted={(text) => {
          changed(text);
          // The button that was pressed is gone, so move focus somewhere useful.
          status.current?.focus();
        }}
      />

      {payments.length ? (
        <>
          <h3>Payments made</h3>
          <ul className="lines" aria-label="Payments made">
            {payments.map((p) => (
              <li key={p.id}>
                <span>
                  {nameOf(p.fromMemberId)} paid {nameOf(p.toMemberId)}
                  <span className="detail">{formatDay(p.paidOn)}</span>
                </span>
                <span className="amount">{formatPeso(p.amountCentavos)}</span>
                <button
                  type="button"
                  onClick={() => undo(p)}
                  disabled={undoing}
                  aria-label={`Undo ${nameOf(p.fromMemberId)} paying ${nameOf(p.toMemberId)} ${formatPeso(p.amountCentavos)}`}
                >
                  Undo
                </button>
              </li>
            ))}
          </ul>
        </>
      ) : null}
      {undoError ? (
        <p role="alert" className="error">
          {undoError}
        </p>
      ) : null}
    </div>
  );
}
