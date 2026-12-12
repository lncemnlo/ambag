import { useState, type FormEvent } from 'react';

import { api, ApiError, type Expense, type Group } from './api';
import { today } from './dates';
import { parsePeso } from './money';

type Errors = Partial<
  Record<'description' | 'amountCentavos' | 'splitWith' | 'spentOn' | 'form', string>
>;

/** Record one expense, split equally among the ticked people. */
export function AddExpenseForm({
  group,
  onAdded,
}: {
  group: Group;
  onAdded: (expense: Expense) => void;
}) {
  const [description, setDescription] = useState('');
  const [amount, setAmount] = useState('');
  const [paidBy, setPaidBy] = useState(group.members[0]?.id ?? 0);
  // Who is left out, so someone added to the group later starts ticked like everyone else.
  const [excluded, setExcluded] = useState<number[]>([]);
  const [spentOn, setSpentOn] = useState(today);
  const [errors, setErrors] = useState<Errors>({});
  const [saving, setSaving] = useState(false);
  const id = (field: string) => `expense-${group.id}-${field}`;
  const splitWith = group.members.map((m) => m.id).filter((m) => !excluded.includes(m));

  async function submit(event: FormEvent) {
    event.preventDefault();
    const amountCentavos = parsePeso(amount);
    const found: Errors = {};
    if (!description.trim()) {
      found.description = 'Say what it was for, like Groceries or Meralco bill.';
    }
    if (amountCentavos === null) found.amountCentavos = 'Enter an amount, like 1,250.50.';
    if (!splitWith.length) found.splitWith = 'Choose at least one person to split with.';
    if (!spentOn) found.spentOn = 'Choose the date.';
    setErrors(found);
    if (amountCentavos === null || Object.keys(found).length) return;

    setSaving(true);
    try {
      const input = { description, amountCentavos, paidBy, splitWith, spentOn };
      const expense = await api.addExpense(group.id, input);
      // Keep who paid, the split and the date: expenses often come in batches.
      setDescription('');
      setAmount('');
      onAdded(expense);
    } catch (e) {
      const fields = e instanceof ApiError ? (e.fieldErrors as Errors) : {};
      const known = fields.description ?? fields.amountCentavos ?? fields.splitWith;
      const message = e instanceof ApiError ? e.message : 'Something went wrong.';
      setErrors(known ? fields : { form: message });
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
      <h3 id={id('title')}>Add an expense</h3>
      <div className="fields">
        <div>
          <label htmlFor={id('description')}>What for</label>
          <input
            id={id('description')}
            value={description}
            onChange={(e) => setDescription(e.target.value)}
            placeholder="Groceries"
            maxLength={80}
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
      </div>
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
      {message('splitWith')}
      {errors.form ? (
        <p role="alert" className="error">
          {errors.form}
        </p>
      ) : null}
      <button type="submit" className="primary" disabled={saving}>
        {saving ? 'Saving…' : 'Add expense'}
      </button>
    </form>
  );
}
