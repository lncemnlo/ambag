import { useEffect, useRef, useState } from 'react';

import { api, ApiError, type Expense, type Group } from './api';
import { formatDay } from './dates';
import { ExpenseForm } from './ExpenseForm';
import { formatPeso } from './money';

/** One expense, with ways to fix or delete it. */
function ExpenseRow({
  group,
  expense,
  onChanged,
  onDeleted,
}: {
  group: Group;
  expense: Expense;
  onChanged: (message: string) => void;
  onDeleted: (message: string) => void;
}) {
  const [mode, setMode] = useState<'view' | 'edit' | 'confirm'>('view');
  const [error, setError] = useState('');
  const [deleting, setDeleting] = useState(false);
  const editButton = useRef<HTMLButtonElement>(null);
  const wasOpen = useRef(false);

  // Closing the form or the question puts keyboard focus back where it was.
  useEffect(() => {
    if (mode === 'view' && wasOpen.current) editButton.current?.focus();
    wasOpen.current = mode !== 'view';
  }, [mode]);

  const { description, amountCentavos, shares, splitType } = expense;
  const nameOf = (id: number) => group.members.find((m) => m.id === id)?.name ?? 'Someone';
  const split =
    splitType === 'EQUAL'
      ? `split with ${shares.map((s) => nameOf(s.memberId)).join(', ')}`
      : `split: ${shares.map((s) => `${nameOf(s.memberId)} ${formatPeso(s.shareCentavos)}`).join(', ')}`;

  async function remove() {
    setDeleting(true);
    setError('');
    try {
      await api.deleteExpense(group.id, expense.id);
      onDeleted(`Deleted ${description}, ${formatPeso(amountCentavos)}.`);
    } catch (e) {
      setError(e instanceof ApiError ? e.message : "Couldn't delete the expense.");
      setDeleting(false);
    }
  }

  if (mode === 'edit') {
    return (
      <li>
        <ExpenseForm
          group={group}
          expense={expense}
          onSaved={(saved) => {
            setMode('view');
            onChanged(`Saved ${saved.description}, ${formatPeso(saved.amountCentavos)}.`);
          }}
          onCancel={() => setMode('view')}
        />
      </li>
    );
  }
  return (
    <li>
      <span>
        {description}
        <span className="detail">
          {nameOf(expense.paidBy)} paid · {formatDay(expense.spentOn)} · {split}
        </span>
      </span>
      <span className="amount">{formatPeso(amountCentavos)}</span>
      {mode === 'confirm' ? (
        <span className="actions" role="group" aria-label={`Delete ${description}?`}>
          <span>Delete this?</span>
          <button type="button" className="danger" onClick={remove} disabled={deleting}>
            {deleting ? 'Deleting…' : 'Yes, delete'}
          </button>
          <button
            type="button"
            autoFocus
            onClick={() => {
              setError('');
              setMode('view');
            }}
          >
            Keep it
          </button>
        </span>
      ) : (
        <span className="actions">
          <button
            type="button"
            ref={editButton}
            onClick={() => setMode('edit')}
            aria-label={`Edit ${description}`}
          >
            Edit
          </button>
          <button
            type="button"
            className="danger"
            onClick={() => setMode('confirm')}
            aria-label={`Delete ${description}`}
          >
            Delete
          </button>
        </span>
      )}
      {error ? (
        <p role="alert" className="error">
          {error}
        </p>
      ) : null}
    </li>
  );
}

export function ExpenseList({
  group,
  expenses,
  onChanged,
  onDeleted,
}: {
  group: Group;
  expenses: Expense[];
  onChanged: (message: string) => void;
  onDeleted: (message: string) => void;
}) {
  return (
    <ul className="lines" aria-label="Expenses">
      {expenses.map((expense) => (
        <ExpenseRow
          key={expense.id}
          group={group}
          expense={expense}
          onChanged={onChanged}
          onDeleted={onDeleted}
        />
      ))}
    </ul>
  );
}
