import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { AddExpenseForm } from './AddExpenseForm';
import { api, ApiError, type Expense, type Group } from './api';
import { today } from './dates';
import { GroupExpenses } from './GroupExpenses';

afterEach(() => vi.restoreAllMocks());

const house: Group = {
  id: 1,
  name: 'Unit 4B',
  createdAt: '2026-12-01T00:00:00Z',
  members: [
    { id: 1, name: 'Ana' },
    { id: 2, name: 'Ben' },
    { id: 3, name: 'Cy' },
  ],
};

const groceries: Expense = {
  id: 5,
  description: 'Groceries',
  amountCentavos: 125050,
  paidBy: 2,
  spentOn: '2026-12-12',
  shares: [{ memberId: 2, shareCentavos: 125050 }],
};

describe('AddExpenseForm', () => {
  it('sends centavos, who paid and only the ticked people', async () => {
    const add = vi.spyOn(api, 'addExpense').mockResolvedValue(groceries);
    const onAdded = vi.fn();
    const user = userEvent.setup();
    render(<AddExpenseForm group={house} onAdded={onAdded} />);

    await user.type(screen.getByLabelText('What for'), 'Groceries');
    await user.type(screen.getByLabelText('Amount (₱)'), '1,250.50');
    await user.selectOptions(screen.getByLabelText('Who paid'), 'Ben');
    await user.click(screen.getByRole('checkbox', { name: 'Cy' }));
    await user.click(screen.getByRole('button', { name: 'Add expense' }));

    expect(add).toHaveBeenCalledWith(1, {
      description: 'Groceries',
      amountCentavos: 125050,
      paidBy: 2,
      splitWith: [1, 2],
      spentOn: today(),
    });
    expect(onAdded).toHaveBeenCalledWith(groceries);
    expect(screen.getByLabelText('What for')).toHaveValue('');
    expect(screen.getByLabelText('Who paid')).toHaveDisplayValue('Ben');
  });

  it('checks every field before calling the API', async () => {
    const add = vi.spyOn(api, 'addExpense');
    const user = userEvent.setup();
    render(<AddExpenseForm group={house} onAdded={vi.fn()} />);

    await user.type(screen.getByLabelText('Amount (₱)'), 'libre');
    for (const name of ['Ana', 'Ben', 'Cy']) {
      await user.click(screen.getByRole('checkbox', { name }));
    }
    await user.click(screen.getByRole('button', { name: 'Add expense' }));

    expect(screen.getByLabelText('What for')).toHaveAccessibleDescription(/Say what it was for/);
    expect(screen.getByLabelText('Amount (₱)')).toHaveAccessibleDescription(
      'Enter an amount, like 1,250.50.',
    );
    expect(screen.getByText('Choose at least one person to split with.')).toBeInTheDocument();
    expect(add).not.toHaveBeenCalled();
  });

  it("puts the API's message under its field and keeps what was typed", async () => {
    vi.spyOn(api, 'addExpense').mockRejectedValue(
      new ApiError('Check the fields.', 400, { amountCentavos: 'That is too much.' }),
    );
    const user = userEvent.setup();
    render(<AddExpenseForm group={house} onAdded={vi.fn()} />);

    await user.type(screen.getByLabelText('What for'), 'Yacht');
    await user.type(screen.getByLabelText('Amount (₱)'), '99999999');
    await user.click(screen.getByRole('button', { name: 'Add expense' }));

    expect(await screen.findByText('That is too much.')).toBeInTheDocument();
    expect(screen.getByLabelText('What for')).toHaveValue('Yacht');
  });

  it('shows other problems as a message for the whole form', async () => {
    vi.spyOn(api, 'addExpense').mockRejectedValue(new ApiError("Couldn't reach the Ambag API.", 0));
    const user = userEvent.setup();
    render(<AddExpenseForm group={house} onAdded={vi.fn()} />);

    await user.type(screen.getByLabelText('What for'), 'Water');
    await user.type(screen.getByLabelText('Amount (₱)'), '50');
    await user.click(screen.getByRole('button', { name: 'Add expense' }));

    expect(await screen.findByRole('alert')).toHaveTextContent("Couldn't reach the Ambag API.");
  });

  it('updates the list and balances after adding', async () => {
    vi.spyOn(api, 'listExpenses').mockResolvedValueOnce([]).mockResolvedValueOnce([groceries]);
    vi.spyOn(api, 'getBalances').mockResolvedValue({ members: [], payments: [] });
    vi.spyOn(api, 'listPayments').mockResolvedValue([]);
    vi.spyOn(api, 'addExpense').mockResolvedValue(groceries);
    const user = userEvent.setup();
    render(<GroupExpenses group={house} />);

    await user.type(await screen.findByLabelText('What for'), 'Groceries');
    await user.type(screen.getByLabelText('Amount (₱)'), '1250.50');
    await user.click(screen.getByRole('button', { name: 'Add expense' }));

    const list = await screen.findByRole('list', { name: 'Expenses' });
    expect(within(list).getByText(/Groceries/)).toBeInTheDocument();
    expect(screen.getByText('Added Groceries, ₱1,250.50.')).toBeInTheDocument();
  });
});

describe('today', () => {
  it("uses the device's own calendar day", () => {
    expect(today(new Date(2026, 0, 5, 1))).toBe('2026-01-05');
  });
});
