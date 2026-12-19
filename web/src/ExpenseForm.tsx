import { useState, type FormEvent } from 'react';

import { api, ApiError, type Expense, type ExpenseInput, type Group, type SplitType } from './api';
import { today } from './dates';
import { formatPeso, parsePeso, toPesoInput } from './money';

type Errors = Partial<
  Record<'description' | 'amountCentavos' | 'splitWith' | 'spentOn' | 'form', string>
>;
type Part = { memberId: number; value: number };

/** Blank and zero both mean "not in this split". */
const isLeftOut = (text: string) => /^0*(\.0*)?$/.test(text.trim());

function parseShares(text: string): number | null {
  const shares = Number(text.trim());
  return /^\d+$/.test(text.trim()) && shares >= 1 && shares <= 100 ? shares : null;
}

/** Record an expense, or fix one when `expense` is given. */
export function ExpenseForm({
  group,
  expense,
  onSaved,
  onCancel,
}: {
  group: Group;
  expense?: Expense;
  onSaved: (expense: Expense) => void;
  onCancel?: () => void;
}) {
  const [description, setDescription] = useState(expense?.description ?? '');
  const [amount, setAmount] = useState(expense ? toPesoInput(expense.amountCentavos) : '');
  const [chosenPayer, setPaidBy] = useState(expense?.paidBy);
  const [splitType, setSplitType] = useState<SplitType>(expense?.splitType ?? 'EQUAL');
  // Who is left out, so someone added to the group later starts ticked like everyone else.
  const [excluded, setExcluded] = useState<number[]>(() =>
    expense
      ? group.members.map((m) => m.id).filter((m) => !expense.shares.some((s) => s.memberId === m))
      : [],
  );
  // What was typed for each person in a custom split.
  const [values, setValues] = useState<Record<number, string>>(() =>
    expense && expense.splitType !== 'EQUAL'
      ? Object.fromEntries(
          expense.shares.map((s) => [s.memberId, String(s.weight ?? toPesoInput(s.shareCentavos))]),
        )
      : {},
  );
  const [spentOn, setSpentOn] = useState(expense?.spentOn ?? today);
  const [errors, setErrors] = useState<Errors>({});
  const [saving, setSaving] = useState(false);

  const id = (field: string) => `expense-${group.id}-${expense?.id ?? 'new'}-${field}`;
  // The person chosen earlier may have been removed from the group since.
  const paidBy = (group.members.find((m) => m.id === chosenPayer) ?? group.members[0])?.id ?? 0;
  const splitWith = group.members.map((m) => m.id).filter((m) => !excluded.includes(m));
  const valueOf = (memberId: number) =>
    values[memberId] ?? (splitType === 'SHARES' && !excluded.includes(memberId) ? '1' : '');

  /** The custom split as numbers, or what to fix. */
  function readParts(): { parts: Part[]; error?: string } {
    const parts: Part[] = [];
    for (const { id: memberId, name } of group.members) {
      const text = valueOf(memberId);
      if (isLeftOut(text)) continue;
      const value = splitType === 'EXACT' ? parsePeso(text) : parseShares(text);
      if (value === null) {
        const hint =
          splitType === 'EXACT' ? 'an amount, like 250.50' : 'a whole number from 1 to 100';
        return { parts, error: `For ${name}, enter ${hint}, or leave it blank.` };
      }
      parts.push({ memberId, value });
    }
    return { parts };
  }

  /** "₱250.00 left to split", so the amounts can be fixed before saving. */
  function remainder(): string {
    const total = parsePeso(amount);
    if (total === null) return 'Leave someone blank if they aren’t part of it.';
    const left = total - readParts().parts.reduce((sum, p) => sum + p.value, 0);
    if (left === 0) return `Adds up to ${formatPeso(total)}.`;
    return left > 0 ? `${formatPeso(left)} left to split.` : `${formatPeso(-left)} too much.`;
  }

  async function submit(event: FormEvent) {
    event.preventDefault();
    const amountCentavos = parsePeso(amount);
    const { parts, error: partsError } =
      splitType === 'EQUAL' ? { parts: [], error: undefined } : readParts();
    const people = splitType === 'EQUAL' ? splitWith.length : parts.length;
    const found: Errors = {};
    if (!description.trim()) {
      found.description = 'Say what it was for, like Groceries or Meralco bill.';
    }
    if (amountCentavos === null) found.amountCentavos = 'Enter an amount, like 1,250.50.';
    if (partsError) found.splitWith = partsError;
    else if (!people) found.splitWith = 'Choose at least one person to split with.';
    else if (
      splitType === 'EXACT' &&
      amountCentavos !== null &&
      parts.reduce((sum, p) => sum + p.value, 0) !== amountCentavos
    ) {
      found.splitWith = `The amounts have to add up to ${formatPeso(amountCentavos)}.`;
    }
    if (!spentOn) found.spentOn = 'Choose the date.';
    setErrors(found);
    if (amountCentavos === null || Object.keys(found).length) return;

    setSaving(true);
    try {
      const input: ExpenseInput = {
        description,
        amountCentavos,
        paidBy,
        spentOn,
        splitType,
        ...(splitType === 'EQUAL' ? { splitWith } : { parts }),
      };
      const saved = expense
        ? await api.updateExpense(group.id, expense.id, input)
        : await api.addExpense(group.id, input);
      if (!expense) {
        // Keep who paid, the split and the date: expenses often come in batches.
        setDescription('');
        setAmount('');
        if (splitType === 'EXACT') setValues({});
      }
      onSaved(saved);
    } catch (e) {
      const fields = e instanceof ApiError ? e.fieldErrors : {};
      const shown: Errors = {
        description: fields.description,
        amountCentavos: fields.amountCentavos,
        splitWith: fields.splitWith ?? fields.parts,
      };
      const message = e instanceof ApiError ? e.message : 'Something went wrong.';
      setErrors(Object.values(shown).some(Boolean) ? shown : { form: message });
    } finally {
      setSaving(false);
    }
  }

  const describe = (field: keyof Errors) => ({
    'aria-invalid': Boolean(errors[field]),
    'aria-describedby': errors[field] ? `${id(field)}-error` : undefined,
  });
  const message = (field: keyof Errors) =>
    errors[field] ? (
      <p id={`${id(field)}-error`} className="error">
        {errors[field]}
      </p>
    ) : null;

  return (
    <form className="expense-form" onSubmit={submit} noValidate aria-labelledby={id('title')}>
      <h3 id={id('title')}>{expense ? `Edit ${expense.description}` : 'Add an expense'}</h3>
      <div className="fields">
        <div>
          <label htmlFor={id('description')}>What for</label>
          <input
            id={id('description')}
            value={description}
            onChange={(e) => setDescription(e.target.value)}
            placeholder="Groceries"
            maxLength={80}
            autoFocus={Boolean(expense)}
            {...describe('description')}
          />
          {message('description')}
        </div>
        <div>
          <label htmlFor={id('amountCentavos')}>Amount (₱)</label>
          <input
            id={id('amountCentavos')}
            value={amount}
            onChange={(e) => setAmount(e.target.value)}
            placeholder="1,250.50"
            inputMode="decimal"
            {...describe('amountCentavos')}
          />
          {message('amountCentavos')}
        </div>
        <div>
          <label htmlFor={id('paidBy')}>Who paid</label>
          <select
            id={id('paidBy')}
            value={paidBy}
            onChange={(e) => setPaidBy(Number(e.target.value))}
          >
            {group.members.map((m) => (
              <option key={m.id} value={m.id}>
                {m.name}
              </option>
            ))}
          </select>
        </div>
        <div>
          <label htmlFor={id('spentOn')}>Date</label>
          <input
            id={id('spentOn')}
            type="date"
            value={spentOn}
            onChange={(e) => setSpentOn(e.target.value)}
            {...describe('spentOn')}
          />
          {message('spentOn')}
        </div>
        <div>
          <label htmlFor={id('splitType')}>Split</label>
          <select
            id={id('splitType')}
            value={splitType}
            onChange={(e) => {
              setSplitType(e.target.value as SplitType);
              setValues({});
              setErrors((found) => ({ ...found, splitWith: undefined }));
            }}
          >
            <option value="EQUAL">Equally</option>
            <option value="EXACT">By exact amounts</option>
            <option value="SHARES">By shares</option>
          </select>
        </div>
      </div>
      {splitType === 'EQUAL' ? (
        <fieldset aria-describedby={errors.splitWith ? `${id('splitWith')}-error` : undefined}>
          <legend>Split equally with</legend>
          {group.members.map((m) => (
            <label key={m.id}>
              <input
                type="checkbox"
                checked={!excluded.includes(m.id)}
                onChange={(e) =>
                  setExcluded((list) =>
                    e.target.checked ? list.filter((x) => x !== m.id) : [...list, m.id],
                  )
                }
              />
              {m.name}
            </label>
          ))}
        </fieldset>
      ) : (
        <fieldset
          className="parts"
          aria-describedby={`${id('parts')}-hint${errors.splitWith ? ` ${id('splitWith')}-error` : ''}`}
        >
          <legend>{splitType === 'EXACT' ? 'Amount for each person (₱)' : 'Shares each'}</legend>
          {group.members.map((m) => (
            <label key={m.id}>
              <span>{m.name}</span>
              <input
                value={valueOf(m.id)}
                onChange={(e) => setValues((v) => ({ ...v, [m.id]: e.target.value }))}
                inputMode={splitType === 'EXACT' ? 'decimal' : 'numeric'}
                placeholder="0"
              />
            </label>
          ))}
          <p id={`${id('parts')}-hint`} className="muted">
            {splitType === 'EXACT'
              ? remainder()
              : 'Someone with 2 shares pays twice as much as someone with 1. Use 0 to leave someone out.'}
          </p>
        </fieldset>
      )}
      {message('splitWith')}
      {errors.form ? (
        <p role="alert" className="error">
          {errors.form}
        </p>
      ) : null}
      <div className="row">
        <button type="submit" className="primary" disabled={saving}>
          {saving ? 'Saving…' : expense ? 'Save changes' : 'Add expense'}
        </button>
        {onCancel ? (
          <button type="button" onClick={onCancel}>
            Cancel
          </button>
        ) : null}
      </div>
    </form>
  );
}
