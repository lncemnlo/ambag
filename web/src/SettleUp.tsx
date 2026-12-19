import { useState, type FormEvent } from 'react';

import { api, ApiError, type Balances } from './api';
import { today } from './dates';
import { formatPeso, parsePeso, toPesoInput } from './money';

type Suggested = Balances['payments'][number];

/** One suggested payment, with a way to record it once the money has changed hands. */
function SuggestedPayment({
  groupId,
  payment,
  onRecorded,
}: {
  groupId: number;
  payment: Suggested;
  onRecorded: (message: string) => void;
}) {
  const [open, setOpen] = useState(false);
  const [amount, setAmount] = useState('');
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);
  const { fromMemberId, toMemberId, fromName, toName, amountCentavos } = payment;
  const id = `pay-${groupId}-${fromMemberId}-${toMemberId}`;

  function start() {
    // Usually the whole amount; editable for part payments.
    setAmount(toPesoInput(amountCentavos));
    setError('');
    setOpen(true);
  }

  async function submit(event: FormEvent) {
    event.preventDefault();
    const paid = parsePeso(amount);
    if (paid === null) {
      setError('Enter an amount, like 1,250.50.');
      return;
    }
    setSaving(true);
    setError('');
    try {
      await api.recordPayment(groupId, {
        fromMemberId,
        toMemberId,
        amountCentavos: paid,
        paidOn: today(),
      });
      setOpen(false);
      onRecorded(`Recorded: ${fromName} paid ${toName} ${formatPeso(paid)}.`);
    } catch (e) {
      const known = e instanceof ApiError;
      setError(known ? (e.fieldErrors.amountCentavos ?? e.message) : 'Something went wrong.');
    } finally {
      setSaving(false);
    }
  }

  return (
    <li>
      <span>
        <strong>{fromName}</strong> pays <strong>{toName}</strong>
      </span>
      <span className="amount">{formatPeso(amountCentavos)}</span>
      {open ? (
        <form className="pay-form" onSubmit={submit} noValidate>
          <label htmlFor={id}>How much did {fromName} pay? (₱)</label>
          <input
            id={id}
            value={amount}
            onChange={(e) => setAmount(e.target.value)}
            inputMode="decimal"
            autoFocus
            aria-invalid={Boolean(error)}
            aria-describedby={error ? `${id}-error` : undefined}
          />
          <button type="submit" className="primary" disabled={saving}>
            {saving ? 'Saving…' : 'Save payment'}
          </button>
          <button type="button" onClick={() => setOpen(false)}>
            Cancel
          </button>
          {error ? (
            <p id={`${id}-error`} role="alert" className="error">
              {error}
            </p>
          ) : null}
        </form>
      ) : (
        <button type="button" onClick={start} aria-label={`Record ${fromName} paying ${toName}`}>
          Record payment
        </button>
      )}
    </li>
  );
}

/** Suggested payments that settle everyone. */
export function SettleUp({
  groupId,
  payments,
  onRecorded,
}: {
  groupId: number;
  payments: Suggested[];
  onRecorded: (message: string) => void;
}) {
  return (
    <>
      <h3>Settle up</h3>
      {payments.length ? (
        <ul className="lines" aria-label="Payments to settle up">
          {payments.map((p) => (
            <SuggestedPayment
              key={`${p.fromMemberId}-${p.toMemberId}`}
              groupId={groupId}
              payment={p}
              onRecorded={onRecorded}
            />
          ))}
        </ul>
      ) : (
        <p className="muted">Everyone is settled.</p>
      )}
    </>
  );
}
